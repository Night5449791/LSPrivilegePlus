# Diagnostic: profile timing/CPU tuning (2026-11-29)

## Purpose

Exhaust data-only tuning of the PI race parameters before opening another attack-code batch. No source code was changed; only PRIV1 execution fields were varied.

## Variants and results

All runs used the batch 2 binary and the fixed physical geometry (`kernel_phys_load = kernel_phys_offset = 0x40000000`), consumer 1/1, single `tcp_zerocopy`, `fallback=none`, KernelSU not loaded, cold boot each time.

| Run | Changed fields | route result | `enforce` after | Panic |
|---|---|---|---|---|
| run14 | `arm_sequence=1`, `hold=20000` | repeated `status=0 clean=1/1 calls=1 success=1` | `1` | no |
| run15 | `arm_sequence=16`, `hold=200000` | repeated `status=0 clean=1/1 calls=1 success=1` | `1` | no |
| run16 | `arm_sequence=1`, `hold=200000` | repeated `status=0 clean=1/1 calls=1 success=1` | `1` | no |
| run17 | CPU pair 4/5 (timing back to 16/20000) | repeated `status=0 clean=1/1 calls=1 success=1` | `1` | no |

Logs: `boot-work/run14-seqA.log`, `run15-seqB.log`, `run16-seqC.log`, `run17-cpu45.log`. Original profile restored to the device afterwards (`profile-consumer.bin`, md5 `dae5322167cacade7b49c630a5db721f`).

## Interpretation

- **Observation**: every timing/CPU variant still reaches a verified consumer write at the route level, yet W1 never clears `/sys/fs/selinux/enforce`. No variant panicked.
- **Inference (bounded)**: the remaining failure is not explained by `arm_sequence`, post-receive hold, or CPU pair. Combined with the boot_id retarget diagnostic (no write observed at either boot_id address), this points toward the write primitive's encoding/tree geometry or the target/value layout rather than race timing.
- **Unknown**: `w1_attempts`, `setup_settle_us`, and `kernelsnitch.collisions` were not swept exhaustively; no device BTF/vmlinux was available to validate `selinux_enforcing = 0x0245bd88`.

## Consequence

Data-only tuning is exhausted. Any further progress requires an L-level attack-code batch targeting `payload_write_layout` / `encode_compact_waiter` / `fake_task.pi_waiters`, with a fresh plan, `cmp_disasm`, and cold-device gate. This diagnostic does not prove which of those is wrong.
