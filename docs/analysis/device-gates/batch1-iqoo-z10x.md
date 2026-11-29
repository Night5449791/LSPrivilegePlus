# Device gate: batch 1 consumer setpriority (tcp), FAIL (2026-11-28)

## Device and entry point

- Model/build: iQOO Z10x V2445A, `PD2445B_A_15.0.21.0.W10.V000L1`.
- `uname -r`: `6.1.145-android14-11-gfa939bde48aa`.
- Entry: adb shell uid 2000, `attr=u:r:shell:s0`, SELinux Enforcing, Seccomp filters 0, KernelSU not loaded.
- Binary: batch 1 build from HEAD `d1dbb2dd`, working-tree diff SHA-256 `01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`.
- Profile: `boot-work/profile-consumer.bin`, PRIV1 v2, consumer 1/1, CPU pair 6/7, `kernel_phys_load = kernel_phys_offset = 0x40000000`, single `tcp_zerocopy` route, `fallback=none`.

## Result

- Batch 1 removed the panic: three cold runs (run5/6/7) completed PI routes with no kernel panic and no reboot; pstore has no new `rt_mutex_adjust_prio_chain` Oops. Before batch 1, run4 with consumer 1/1 panicked on the first route.
- Route now produces writes: run5/6/7 repeatedly reached `tcp route done=1 calls=1 success=1 status=0 clean=1/1 step=0 errno=0` and `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`. This is the first observed successful PI route on this device.
- W1 still fails: `victim::verify_selinux_stage` reads `/sys/fs/selinux/enforce` as `1`; native reports `Write 1 failed`. No `SELinux permissive`, no `child is root!`, no `exploit complete`, no KernelSU handoff.
- run5 and run8 are complete cold runs. run8 had 12 successful `route_done status=0 clean=1/1` events and still ended at `Write 1 failed`; no panic, device stayed online. run6/run7 were truncated because the USB cable was unplugged after reboot (operator explanation), not by a kernel fault; they are not used as PASS evidence.
- Verdict: **FAIL** for the gate (no root), but batch 1 achieved its narrow goal of eliminating the sched_setattr panic path and enabling a verified PI route write.

## Logs

- Local: `boot-work/run5-batch1.log`, `run5-batch1.clean.log`, `run6-batch1.log`, `run7-batch1.log`, `run8-batch1.log`.
- Device dump attempt: `Download/lsprivilege-debug-log/batch1-cli` could not be created because `/sdcard/Download` was absent at that moment; console logs are the authoritative record.
- Panic evidence from the pre-batch run: `boot-work/pstore-run4.txt` (`rt_mutex_adjust_prio_chain → do_translation_fault`, bootreason `kernel_panic`).

## Change description

`support::setpriority_tid()` replaces `support::sched_setattr_tid()` only at the consumer trigger in `race/threads.cpp`. Nice rotation, inflight/call accounting, max_calls break, and futex fallback remain in the same order. wire/profile/Kotlin contracts are untouched.

## Verification performed

- `make -C src native-host-tests`: the target stops at `tcp_zerocopy_route_test` because host x86_64 cannot assemble the AArch64 `yield` instruction. This is an environment limitation, not a source failure. The 13 host-test binaries that did build were executed and all passed.
- `ANDROID_NDK_HOME=... make -C src lsprivilege`: exit 0, zero compiler warnings.
- `make -C src lint-tidy`: exit 0, zero user-code findings.
- `tools/cmp_disasm.py`: strict FAIL because `consumer_thread` is intentionally changed; four LAYOUT-SHIFTs are address-only. Reviewed in `batch1-shape-review.md` / `_ZH.md`.

## Not done / unknown

- No second completely captured cold run after run5; run6/7 were truncated by adb.
- Why the successful route write does not clear `/sys/fs/selinux/enforce` is unresolved. Candidate: fake waiter `task` still points to `init_task` with NULL `pi_blocked_on`, so the PI chain write lands somewhere other than `selinux_enforcing`. This is batch 2 scope, not proven here.
- No KernelSU module load, no auto-root app work, no BROM/EDL.
