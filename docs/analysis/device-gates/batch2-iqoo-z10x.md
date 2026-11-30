# Device gate: batch 2 fake waiter task (tcp), FAIL (2026-11-29)

## Device and entry point

- Model/build: iQOO Z10x V2445A, `PD2445B_A_15.0.21.0.W10.V000L1`.
- `uname -r`: `6.1.145-android14-11-gfa939bde48aa`.
- Entry: adb shell uid 2000, SELinux Enforcing, Seccomp filters 0, KernelSU not loaded.
- Binary: batch 2 build from HEAD `d1dbb2dd`, working-tree diff SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`.
- Profile: same `boot-work/profile-consumer.bin` as batch 1 (CPU pair 6/7, consumer 1/1, single `tcp_zerocopy`, `fallback=none`).

## Result

- Runtime task discovery worked: every W1 attempt logged `waiter task discovered=0xffffff80...` and `tcp route enter ... task=0xffffff80...` with a non-init_task value (e.g. `ffffff8021fb8000`, `ffffff8020f83f00`). No `waiter task discovery refused` line appeared.
- Route behavior unchanged from batch 1: repeated `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`.
- W1 still fails: `/sys/fs/selinux/enforce` remains `1`, native reports `Write 1 failed`. No `SELinux permissive`, `child is root!`, `exploit complete`, or KernelSU handoff.
- Two complete cold runs (run9, run10), USB cable stayed connected. Neither panicked; device remained online after both.
- Verdict: **FAIL** (no root). Batch 2 achieved its narrow observable goal (runtime task address used in `zc[0x28]`) but did not make W1 effective.

## Logs

- Local: `boot-work/run9-batch2.log`, `run10-batch2.log`.
- Device log dump directory was not recreated for CLI runs; console logs are authoritative.
- No new pstore Oops; `KERNEL-PANIC-01` not triggered in this batch.

## Change description

`waiter->task` for the on-stack waiter now comes from `PiRace::waiter_task`, resolved by two agreeing `perf_find_task()` samples before `waiter_ready`, validated by `in_direct_map()`, and fail-closed to 0. `PiRace::reset()` clears it. The sprayed payload fake waiter in `support/util.cpp` was intentionally left on `slide_init_task()` (documented open decision).

## Verification performed

- Host: 13 buildable tests pass; full target blocked by x86_64 inability to assemble AArch64 `yield` (environment limit).
- Build: `ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` exit 0, zero warnings.
- Lint: `make -C src lint-tidy` exit 0, zero user-code findings.
- Shape: `cmp_disasm` strict FAIL by design; four differences reviewed in `batch2-shape-review.md` / `_ZH.md`.

## Not done / unknown

- No KernelSU module load, no auto-root app work, no BROM/EDL.
- Why W1 still fails is unresolved. Candidates: (a) sprayed payload fake waiter still uses init_task, (b) the perf-sampled task is not the thread whose `pi_blocked_on` points at the overwritten waiter, (c) the PI chain reaches the crafted relink but the write value/destination still misses `selinux_enforcing`. None is proven by this gate.
- `perf_find_task()` results were not independently verified against `/proc/self/task/<tid>`; only the two-vote agreement and direct-map checks were applied.
