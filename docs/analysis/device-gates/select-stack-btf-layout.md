# Device gate: select_stack BTF word-table alignment (2026-11-29), FAIL

## Device and entry point

- Model/build: iQOO Z10x V2445A, `PD2445B_A_15.0.21.0.W10.V000L1`.
- `uname -r`: `6.1.145-android14-11-gfa939bde48aa`.
- Entry: adb shell uid 2000, SELinux Enforcing, Seccomp filters 0, KernelSU not loaded.
- Binary: BTF word-table batch, working-tree diff SHA-256 `3f68b1c7bf1ce86a3c3d05ee27cc91ed86ac13fb9ca6042cab40fd76d4c44d60`.
- Profile: `profile-select.bin` (`waiter_shift=1`, `compact_waiter=1`, single `select_stack`, `fallback=none`), CPU pair 6/7.

## Result

- Compact waiter word table was changed from tokay indices 2/5/8/9/10/12 to the BTF-derived 0/3/6/7/8/10. The setup log confirms the intended placement: `in1=<value>`, `in2=0`, `in3=<target>`, `in4=<value>`, `out0=0`, `out1=<target>`, `out2=<fake_task>`, `out3=<fake_lock>`, `out4=<prio>`, `ex0=0`, `ex1=0`.
- Route still reaches `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`.
- W1 still fails: `/sys/fs/selinux/enforce` stays `1`, `Write 1 failed`; no `child is root!`, no `exploit complete`, no KernelSU handoff.
- run25 retargeted W1 to boot_id (`0x0247d390`) with the new layout: boot_id unchanged before/after, no panic. The write primitive still produced no observable kernel write.
- Two cold runs (run24, run25), no panic, device online. Original `profile-consumer.bin` restored.

## Verification performed

- Host: 13 built tests pass; full target blocked by x86_64 inability to assemble AArch64 `yield` (environment limit).
- Build: NDK build exit 0, zero warnings.
- Lint: 0 user-code findings.
- Shape: `cmp_disasm` against batch-2 baseline returns PASS with the already-reviewed LAYOUT-SHIFT annotations. Note the six targets do not include select-route functions, so this is only a partial guard.

## Interpretation

- **Observation**: the report's BTF waiter layout is now reproduced exactly in the on-stack fd_set words, and it did not change the outcome.
- **Inference (bounded)**: the W1 failure is not caused by the tokay-vs-BTF word offset. Combined with the boot_id diagnostic, off-by-8 check, timing/CPU sweep, and disproved `RANDOM_KMALLOC_CACHES` hypothesis, no remaining hypothesis from `coolapk.md` explains the failure.
- **Unknown**: device vendor rtmutex patch behaviour, exact rb-erase write semantics on this kernel, and any additional vivo mitigation (`vr`, `mem_hooks`, `smpu_hook_v1`, `vivo_rms`) remain unverified.

## Verdict

**FAIL** (no root). No further blind attack-code change is justified. Next step requires device kernel source/BTF or a different exploit.
