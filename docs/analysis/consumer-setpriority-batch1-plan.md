# Consumer setpriority batch 1 plan (2026-11-28)

## Current state and baseline

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`.
- Baseline binary: `boot-work/baseline/lsprivilege-before-batch1`, SHA-256 `03699bd8a6b77e2e2bde9b2010a7cee98125db79a6794560e1cc139e88cfcb1c`. It is the binary built from this HEAD; it is **not** a device-gated PASS baseline (no route has produced a verified write on this device), so `cmp_disasm` is used only as a shape guard.
- Device: iQOO Z10x V2445A, `uname -r = 6.1.145-android14-11-gfa939bde48aa`, build `PD2445B_A_15.0.21.0.W10.V000L1`, Android 15, SELinux Enforcing.
- Profile: local HOCON `boot-work/profile-fixed.conf`, physical geometry corrected to `kernel_phys_load = kernel_phys_offset = 0x40000000`; generated PRIV1 `boot-work/profile-consumer.bin` restores `consumer_max_calls = 1 / consumer_burst_calls = 1`.
- Observed runs: run1/2/3 with consumer 0 produced `calls=0 success=0`; run4 with consumer 1 produced `tcp route enter` then a kernel panic, bootreason `kernel_panic`, pstore stack `rt_mutex_adjust_prio_chain → _raw_spin_trylock → do_translation_fault` from `rcu_boost_kthread`.
- Source fact: `src/core/race/threads.cpp:134` calls `support::sched_setattr_tid()`. There is no `setpriority` anywhere in `src/core`. Historical report `coolapk.md` §2.5 identifies this exact call as the panic source: `sched_setattr` is rejected by SELinux (EPERM) but the kernel walks the PI chain before the LSM check, touching the overwritten waiter.

## Goals and constraints

Goal: make the consumer trigger the PI walk with `setpriority(PRIO_PROCESS, tid, nice)` instead of `sched_setattr`, so the PI walk happens without the SELinux-before-walk panic path, before any attempt to change the fake waiter's `task` value.

Non-goals: no `task` pointer change, no fake waiter layout change, no route/wire/profile format change, no new route, no Kotlin/UI/auto-root app work, no `kernelsnitch/` changes, no `LegacyProfileConverter.kt` changes.

Constraints: preserve statement order around the race window; no new mutable global state; zero compiler warnings; zero clang-tidy findings; no behavior change outside the consumer trigger; device runs are cold-boot, single-route, KernelSU-unloaded, and archived; failures archived on the same terms as passes.

## Change list

| File | Change | Reason |
|---|---|---|
| `src/core/support/decls.hpp` | Declare `long setpriority_tid(int32_t tid, int32_t nice_value);` next to `sched_setattr_tid` | Keep the syscall behind the existing support boundary and host-compilable |
| `src/core/support/util.cpp` | Implement `setpriority_tid()` using `setpriority(PRIO_PROCESS, tid, nice_value)` with `errno = 0` and an error log mirroring `sched_setattr_tid` | Replace the SELinux-blocked trigger without changing the wrapper's shape |
| `src/core/race/threads.cpp` | Replace the `sched_setattr_tid()` call at line 134 with `setpriority_tid()`; keep the `FUTEX_LOCK_PI`/`FUTEX_UNLOCK_PI` fallback and the `consumer_success` accounting | Install the report's key fix; preserve all race-window statement order and cleanup |

`src/core/support/util.cpp` keeps `sched_setattr_tid` unchanged: other code may still call it, and removing it would broaden the batch.

## Data-flow / control-flow differences

```mermaid
sequenceDiagram
    participant O as owner thread
    participant W as waiter thread
    participant C as consumer thread
    participant K as kernel rtmutex
    Note over C,K: Before batch 1
    C->>K: sched_setattr(SCHED_BATCH, nice)
    K->>K: PI chain walk (before LSM check)
    K-->>C: EPERM (SELinux)
    K->>K: walk touches overwritten waiter -> panic risk
    Note over C,K: After batch 1
    C->>K: setpriority(PRIO_PROCESS, tid, nice)
    K->>K: PI chain walk
    K-->>C: 0 or errno; fallback unchanged
    K->>K: no EPERM-before-walk path
```

Invariants: `consumer_go` sequencing, `consumer_inflight` set/clear, `consumer_calls` counting, nice rotation `(calls % 19) + 1`, and the futex fallback remain byte-for-byte in the same order. Only the syscall used to request the nice change is replaced.

## Compatibility and rollback

PRIV1 v2, Kotlin/Native field tables, route catalog, profile schema, and device profile files are untouched. Rollback is a one-line revert of the three files above. No new state is added to `ExploitSession`; the wrapper returns `long` exactly as before. Failure remains a route failure with the existing dirty/clean semantics.

## Verification matrix

| Batch | Command | Expected |
|---|---|---|
| Host | `make -C src native-host-tests` | All existing tests pass; no new test required because the changed symbol has no host stub |
| Build | `ANDROID_NDK_HOME=... make -C src lsprivilege` | Exit 0, zero warnings |
| Lint | `make -C src lint-tidy` | 0 findings |
| Shape | `python3 tools/cmp_disasm.py boot-work/baseline/lsprivilege-before-batch1 build/native/lsprivilege` | 6 mandated functions `IDENTICAL (strict)`; consumer function expected to differ only by the syscall wrapper call, recorded as reviewed annotation if reported |
| Device gate | Cold boot, single tcp route, CPU pair 6/7, KernelSU not loaded, `--load-prebuilt-profile profile-consumer.bin`; >= 2 runs | No panic; log reaches `route_done` with `status=0 clean=1/1`; record whether `verified write` appears. A panic is reported, not hidden |
| Archive | Device `Download/lsprivilege-debug-log/<time>/` plus local `boot-work/run<N>.log` and pstore on panic | commit, uname, uptime, logs, and outcome recorded in a separate gate note |

`KERNEL-PANIC-01` attribution discipline: one panic does not prove the code change caused it; require same-build reproduction, a cold-device rerun, and stack evidence.

## Explicit preservation

Unchanged: `kernelsnitch/`, `LegacyProfileConverter.kt`, `profile/binary.cpp` field table and PRIV1 v2 version, `RouteKind`/`kRouteCatalog`, frontend/backend components, `PayloadPage` and `put32/put64`, session singleton and `g_direct_map_end`, all waiter/payload offsets, `arm_sequence`/`hold` semantics, and the v1 conversion path. `sched_setattr_tid()` remains defined for compatibility.

## Progress

- [x] User approval for batch 1 (2026-11-28)
- [x] Design and plan document
- [x] Implement `setpriority_tid()` and switch the consumer call
- [x] Host tests (13 built tests pass; full target blocked by x86_64 AArch64 `yield`), NDK build (zero warnings), clang-tidy (zero user-code findings)
- [x] `cmp_disasm` shape check (strict FAIL by design; reviewed in `device-gates/batch1-shape-review.md`)
- [x] Cold-device gate: run5 complete, run6/7 truncated by adb; recorded as FAIL in `device-gates/batch1-iqoo-z10x.md`
- [ ] Decide whether batch 2 (fake waiter `task`) is needed
