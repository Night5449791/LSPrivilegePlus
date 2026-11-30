English | [简体中文](fake-waiter-task-batch2-plan_ZH.md)

# Fake waiter task runtime resolution plan (2026-11-29)

## Current state and baseline

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`. Batch 1 is an uncommitted three-file source diff (SHA-256 `01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`).
- Batch 1 binary snapshot: `boot-work/baseline/lsprivilege-after-batch1`, SHA-256 `3974baf374ebf81267e712a8a2e854ed16facbda9ecdb6b6c7dd8e63b9ee7165`. It is the primary `cmp_disasm` baseline. It is not a device-gate PASS baseline (W1 failed), so shape comparison remains a guard, not a correctness proof.
- Device gate `device-gates/batch1-iqoo-z10x.md`: iQOO Z10x V2445A, `uname -r = 6.1.145-android14-11-gfa939bde48aa`, adb shell uid 2000, CPU pair 6/7, single `tcp_zerocopy` route, KernelSU not loaded. Two complete cold runs (run5, run8) reached `route_done status=0 clean=1/1 calls=1 success=1` with no panic, but W1 still failed (`/sys/fs/selinux/enforce = 1`, `Write 1 failed`); no root, no handoff.
- Unproven candidate cause: `waiter->task` is still `slide_init_task()` and `init_task->pi_blocked_on == NULL`, so the PI walk stops before the crafted relink reaches `selinux_enforcing` (`coolapk.md` §4.1.2).
- The on-stack waiter field that the TCP route writes is `src/core/route/tcp_zerocopy_route.cpp:266` (`zc[0x28]`). The sprayed payload fake waiter (`src/core/support/util.cpp:379`) is built before the race threads exist, so it cannot use the waiter thread's own address in this batch.
- L-level change; user approval recorded on 2026-11-28.

## Goals and constraints

Goal: replace the hard-coded init_task address in the on-stack waiter's `task` field with the waiting thread's runtime `task_struct`, resolved before the PI window, so the PI walk can follow a non-NULL `pi_blocked_on` into the crafted relink and reach the W1 write.

Non-goals: no trigger change (batch 1 `setpriority_tid()` stays), no sprayed-payload fake waiter change, no waiter layout change, no wire/profile/Kotlin change, no new route, no Kotlin/UI, no `kernelsnitch/` or `LegacyProfileConverter.kt`, no W2/W3/handoff work.

Constraints: discovery runs before `waiter_ready.store(1)`; no perf/mmap/allocation/syscall inside the PI window; no new mutable global (the value lives in the session-owned `PiRace`); fail closed with a named diagnostic, never fall back to init_task; zero compiler warnings, zero clang-tidy findings; preserve race-window and cleanup statement order; device runs cold, single-route, KernelSU-unloaded, at least two complete runs, failures archived like passes.

## Change list

| File | Change | Reason |
|---|---|---|
| `src/core/race/pi_race.h` | Add `std::atomic<uintptr_t> waiter_task;` documented as written once by the waiter thread before `waiter_ready`, read by the TCP route, cleared by `reset()` | Publish the runtime address through the existing session-owned race object |
| `src/core/race/pi_race.cpp` | Clear `waiter_task` in `reset()` next to `waiter_tid` | Prevent a stale address from an earlier write round |
| `src/core/race/threads.cpp` | In `waiter_thread()`, after `disable_rseq_for_thread()` and before `FUTEX_LOCK_PI`/`waiter_ready`, call `attack::perf_find_task()` twice, require agreement and `in_direct_map()`, store to `race->waiter_task`; on failure log a named refusal and store 0 | Resolve the blocked thread's own task_struct outside the PI window; fail closed |
| `src/core/route/tcp_zerocopy_route.cpp` | Replace `slide_init_task()` at line 266 with `race->waiter_task.load()`, include it in `tcp route enter`, and if it is 0 fail with a new step code before `punch_go.store(1)` | This is the `zc[0x28]` field the PI walk dereferences |
| `src/core/support/util.cpp` | Unchanged in this batch | The sprayed payload fake waiter is built before race threads exist; changing it would require an unproven main-thread perf result. Recorded as a known limitation |
| Evidence only: `boot-work/baseline/lsprivilege-after-batch1` | Snapshot recorded above | Primary shape baseline |

`attack::perf_find_task()` in `attack/ops.cpp` and `in_direct_map()` in `attack/ops.hpp` are reused unchanged; no new symbol is added to the host stub.

## Data-flow / control-flow differences

```mermaid
sequenceDiagram
    participant W as waiter thread
    participant P as perf_find_task
    participant R as PiRace.waiter_task
    participant T as TCP route execute
    participant K as kernel rtmutex PI walk
    participant F as sprayed fake task page
    participant V as selinux_enforcing
    Note over W,K: Before batch 2
    T->>K: zc[0x28] = slide_init_task() (static init_task alias)
    K->>K: task = init_task; pi_blocked_on == NULL, walk stops
    Note over W,K: After batch 2
    W->>P: perf_find_task() x2 before waiter_ready
    P-->>W: agreed direct-map task_struct (or 0)
    W->>R: waiter_task = agreed address
    T->>K: zc[0x28] = R.waiter_task
    K->>K: task->pi_blocked_on -> overwritten waiter -> fake_lock
    K->>F: requeue into fake_task.pi_waiters (crafted empty tree)
    F->>V: rb relink writes the page-derived value
```

Invariants: `consumer_go`, `consumer_inflight`, `consumer_calls`, nice rotation `(calls % 19) + 1`, futex fallback, `arm_sequence`/`post_hold`, and `prepare → execute → disarm → destroy` keep their exact order. The other `zc` words, sprayed payload bytes, write value and target are unchanged.

## Compatibility and rollback

PRIV1 v2, both field tables, Kotlin `NativeProfile.kt`, `RouteKind`/`kRouteCatalog`, profile schema and device profile files are untouched. No `ExploitSession` field is added. Rollback is a four-file revert (`pi_race.h`, `pi_race.cpp`, `threads.cpp`, `tcp_zerocopy_route.cpp`); the rebuilt binary must match the batch-1 shape guard. Discovery failure is a named route failure, not a silent init_task fallback.

## Verification matrix

| Check | Command / condition | Expected |
|---|---|---|
| Host | `make -C src native-host-tests` | The 13 buildable tests pass; full target blocked by x86_64 inability to assemble AArch64 `yield` (environment limit, recorded) |
| Build | `ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` | Exit 0, zero compiler warnings |
| Lint | `make -C src lint-tidy` | 0 user-code findings |
| Shape | `python3 tools/cmp_disasm.py boot-work/baseline/lsprivilege-after-batch1 build/native/lsprivilege` | `owner_thread`/`do_one_write` strict-identical; `waiter_thread` is an intended diff; other differences must be reviewed address-only shifts. Record in `device-gates/batch2-shape-review.md` |
| Device gate | Cold boot, CPU pair 6/7, one `tcp_zerocopy` route, KernelSU not loaded, batch-1 profile, >= 2 complete runs | No panic; `tcp route enter ... task=<non-init_task>`; `route_done status=0 clean=1/1`; narrow evidence `enforce 1 -> 0` and `Write 1 complete`; full PASS also needs `child is root!`, `exploit complete`, `KernelSU ready` |
| Archive | Device `Download/lsprivilege-debug-log/<time>/`, local `boot-work/run<N>-batch2.log`, pstore on panic | Gate note with commit, uname, uptime, CPU pair, run count, logs, verdict; failures archived on the same terms |

`KERNEL-PANIC-01`: one panic does not prove causation; require same-build reproduction, a cold-device rerun, and stack evidence. Compare with the known stack `rt_mutex_adjust_prio_chain → _raw_spin_trylock → do_translation_fault`.

## Explicit preservation

Unchanged: `kernelsnitch/`, `LegacyProfileConverter.kt`, PRIV1 v2 and both field tables, `RouteKind`/`kRouteCatalog`, frontend/backend components, `PayloadPage` and `put32/put64`, session singleton and `g_direct_map_end`, all waiter/payload offsets, batch 1's `setpriority_tid()` and `sched_setattr_tid()`, sprayed payload bytes, and the v1 conversion path.

## Progress

- [x] User approval for batch 2 (2026-11-28)
- [x] Read-only investigation and plan document (2026-11-29)
- [x] Baseline snapshot recorded
- [x] Implement the four listed files
- [x] Host tests (13 built tests pass; full target blocked by x86_64 AArch64 `yield`), NDK build (zero warnings), clang-tidy (0 user-code findings)
- [x] `cmp_disasm` shape check and reviewed record in `device-gates/batch2-shape-review.md`
- [x] Cold-device gate: run9/run10 complete, no panic; recorded as FAIL in `device-gates/batch2-iqoo-z10x.md`
- [ ] Decide whether the sprayed payload fake waiter needs a follow-up batch
