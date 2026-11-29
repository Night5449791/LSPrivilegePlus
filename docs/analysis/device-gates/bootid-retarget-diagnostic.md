# Diagnostic: retarget W1 to boot_id (2026-11-29)

## Purpose

Decide whether the W1 failure is caused by a wrong target offset/value layout or by the write primitive never landing. This is a **data-only** experiment: no attack code was changed.

## Method

- Baseline source profile: `boot-work/profile-fixed.conf` from batch 2, with runtime `waiter_task` enabled in the binary.
- Two temporary PRIV1 profiles were generated with only `offset.selinux_enforcing` changed:
  1. `38261648` = `0x0247d390` (sysctl bootid table entry; `coolapk.md` §2.7.3 observed that writing here changes `boot_id`).
  2. `35684744` = `0x02208188` (the value `coolapk.md` concluded is the real `random_boot_id_data`).
- Binary: batch 2 `build/native/lsprivilege` (no code changes).
- Device: iQOO Z10x, `6.1.145-android14-11-gfa939bde48aa`, CPU pair 6/7, one tcp route, KernelSU not loaded.
- `/proc/sys/kernel/random/boot_id` and `/sys/fs/selinux/enforce` were read before and after each run.

## Observations

| Run | W1 target in log | route status | boot_id before | boot_id after | enforce after |
|---|---|---|---|---|---|
| run11 | `ffffff800247d390` | `status=0 clean=1/1 calls=1 success=1` repeatedly | `9d7904fd-555b-4331-9ff7-d110c96e0a56` | unchanged | `1` |
| run13 | `ffffff8002208188` | `status=0 clean=1/1 calls=1 success=1` repeatedly | `9d7904fd-555b-4331-9ff7-d110c96e0a56` | unchanged | `1` |

An intermediate run12 used a decimal typo (`0x02211f88`) and is not used as evidence. No panic occurred in any diagnostic run. Logs: `boot-work/run11-bootid-diag.log`, `run12-randombootid-diag.log`, `run13-randombootid-diag.log`. The original profile (`profile-consumer.bin`) was restored to the device afterwards.

## Interpretation

- **Observation**: with both candidate boot_id targets, the PI route still reports a verified consumer write, yet `boot_id` does not change.
- **Inference (bounded)**: the rb-erase write primitive is either not occurring, or its value/destination does not correspond to the addresses we targeted. This is not consistent with "the write works but only the `selinux_enforcing` offset is wrong".
- **Unknown**: no vmlinux/BTF on this host was available to confirm either target against the real symbol, and boot_id was read only after the run rather than after each individual write. A transient overwrite restored before the read cannot be excluded.
- **Consequence**: changing another `waiter->task` field (the proposed batch 3) is unlikely to help; the write encoding/tree geometry or race timing is a better next target. This diagnostic does not prove which one is wrong.

## Not done

No KernelSU, no auto-root app, no BROM/EDL, no attack-code change.
