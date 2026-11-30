英文版：[timing-tuning-diagnostic.md](timing-tuning-diagnostic.md)

# 诊断：profile 时序/CPU 调参（2026-11-29）

## 目的

在做下一个攻击代码批次前，穷尽纯数据侧的 PI 竞态参数调节。未改任何源码，只改 PRIV1 的 execution 字段。

## 变体与结果

所有运行都用批次 2 二进制、已修正物理几何（`kernel_phys_load = kernel_phys_offset = 0x40000000`）、consumer 1/1、单 `tcp_zerocopy`、`fallback=none`、未加载 KernelSU，每次冷机。

| 运行 | 改动字段 | route 结果 | 之后 enforce | panic |
|---|---|---|---|---|
| run14 | `arm_sequence=1`, `hold=20000` | 多次 `status=0 clean=1/1 calls=1 success=1` | `1` | 无 |
| run15 | `arm_sequence=16`, `hold=200000` | 多次 `status=0 clean=1/1 calls=1 success=1` | `1` | 无 |
| run16 | `arm_sequence=1`, `hold=200000` | 多次 `status=0 clean=1/1 calls=1 success=1` | `1` | 无 |
| run17 | CPU 对 4/5（时序恢复 16/20000） | 多次 `status=0 clean=1/1 calls=1 success=1` | `1` | 无 |

日志：`boot-work/run14-seqA.log`、`run15-seqB.log`、`run16-seqC.log`、`run17-cpu45.log`。结束后已恢复原 profile（`profile-consumer.bin`，md5 `dae5322167cacade7b49c630a5db721f`）。

## 解释

- **观察**：每种时序/CPU 变体仍能在 route 层达到 consumer 写入验证，但 W1 从未清掉 `/sys/fs/selinux/enforce`；无变体 panic。
- **推断（有界）**：剩余失败不能用 `arm_sequence`、post-receive hold 或 CPU 对解释。结合 boot_id 重定向诊断（两个 boot_id 地址都看不到写入），更可能是写原语的编码/树几何或目标/值布局，而不是竞态时序。
- **未知**：`w1_attempts`、`setup_settle_us`、`kernelsnitch.collisions` 未穷举；本机无设备 BTF/vmlinux，无法验证 `selinux_enforcing = 0x0245bd88`。

## 后果

数据侧调参已穷尽。要继续必须开新的 L 级攻击代码批次，目标应是 `payload_write_layout` / `encode_compact_waiter` / `fake_task.pi_waiters`，需重新出计划、`cmp_disasm` 与冷机门禁。本诊断不证明其中哪一个错。
