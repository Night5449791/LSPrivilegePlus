English | [简体中文](write-primitive-diagnostic-plan_ZH.md)

# Write primitive diagnostic plan (2026-11-29)

## Current state and baseline

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`; batches 1 and 2 are uncommitted source diffs (combined SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`).
- Baseline binary: `boot-work/baseline/lsprivilege-after-batch2`, SHA-256 `40e34cfeef2b4c3890f41677c1067b7c3ac444beb04d8a79f795fd9a59219b05`.
- Device: iQOO Z10x V2445A, `6.1.145-android14-11-gfa939bde48aa`, adb shell uid 2000, CPU pair 6/7, single `tcp_zerocopy`, KernelSU not loaded.
- Evidence chain: batch 1 removed the sched_setattr panic and produced the first verified PI route; batch 2 replaced the on-stack waiter's `task` with a runtime address; boot_id retargeting (`bootid-retarget-diagnostic.md`) and timing/CPU sweeps (`timing-tuning-diagnostic.md`) all failed to produce any observable kernel write. No log currently prints the actual write address/value produced by the rb-erase primitive.
- User approved continuing on 2026-11-29.

## Goals and constraints

Goal: emit one log line per write attempt showing the computed rb-erase write tuple and the crafted object addresses, so a real device run can distinguish "primitive never wrote" from "wrote to the wrong place/value".

Non-goals: no change to the rb-erase tuple itself, no change to waiter/task handling, no change to profile/wire/Kotlin, no new route, no KernelSU or auto-root app work, no reordering of the race window.

Constraints: the log MUST be emitted in `prepare_skb_payload()` before race threads exist; no logging or allocation inside the PI window; zero compiler warnings and zero clang-tidy findings; the six `cmp_disasm` functions must remain byte-identical because this change touches none of them.

## Change list

| File | Change | Reason |
|---|---|---|
| `src/core/support/util.cpp` | In `prepare_skb_payload()` immediately after `payload_write_layout()` resolves `write_pc/write_right/write_left`, add one `pr_info` with `pc`, `right`, `left`, `fake_task`, `fake_lock`, `base`, and the W1 target from the request | This is the only place the write tuple exists, and it runs before the race threads are created |

No other source file changes. `src/core/support/decls.hpp`, `ops.*`, `threads.cpp`, `tcp_zerocopy_route.cpp`, and the backend stay untouched.

## Data-flow / control-flow differences

```mermaid
sequenceDiagram
    participant B as backend attack_write
    participant U as prepare_skb_payload
    participant L as log
    participant R as tcp route / PI window
    B->>U: write request
    U->>U: payload_write_layout -> pc/right/left
    U->>L: one pr_info (prepare phase, before threads)
    U-->>B: prepared page
    B->>R: start threads / PI window (unchanged)
```

Invariant: the only behavioral addition is one formatted log before `run_main_route_threads()`. All write values, offsets, object layout, and race-window statement order are unchanged.

## Compatibility and rollback

PRIV1 v2, Kotlin/field tables, route catalog, profile schema, and device profile files are untouched. Rollback is a one-line revert in `util.cpp`. The six shape-guarded functions are expected to be strictly identical; if `do_one_write` shifts, the change is not in scope and must be investigated.

## Verification matrix

| Check | Command / condition | Expected |
|---|---|---|
| Host | `make -C src native-host-tests` | 13 built tests pass; full target blocked by x86_64 inability to assemble AArch64 `yield` (environment limit) |
| Build | `ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` | Exit 0, zero warnings |
| Lint | `make -C src lint-tidy` | 0 user-code findings |
| Shape | `python3 tools/cmp_disasm.py boot-work/baseline/lsprivilege-after-batch2 build/native/lsprivilege` | All six functions `IDENTICAL (strict)`; any diff stops the batch |
| Device | Cold boot, CPU 6/7, one tcp route, batch-2 profile, KernelSU not loaded, 1-2 runs | New `write primitive pc=... right=... left=...` line appears; device stays online; no panic |
| Archive | Local `boot-work/run<N>-diag.log`; device enforce/boot_id before and after | Diagnostic note with commit, uname, uptime, observed tuple, verdict |

## Explicit preservation

Unchanged: batches 1 and 2 code, `kernelsnitch/`, `LegacyProfileConverter.kt`, PRIV1 v2 and both field tables, `RouteKind`/`kRouteCatalog`, `PayloadPage` and `put32/put64`, session singleton, `g_direct_map_end`, all waiter/payload offsets, v1 conversion path, and every statement inside the PI window.

## Progress

- [x] User approval (2026-11-29)
- [x] Plan document
- [ ] Implement one log line in `util.cpp`
- [ ] Host tests, NDK build, clang-tidy, `cmp_disasm`
- [ ] Cold-device diagnostic run(s) and archive
- [ ] Decide the actual fix based on observed tuple
