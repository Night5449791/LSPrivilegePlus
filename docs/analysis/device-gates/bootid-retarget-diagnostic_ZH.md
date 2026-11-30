英文版：[bootid-retarget-diagnostic.md](bootid-retarget-diagnostic.md)

# 诊断：把 W1 目标改为 boot_id（2026-11-29）

## 目的

区分 W1 失败是"目标偏移/值布局错"还是"写原语根本没落"。这是**纯数据**实验，未改攻击代码。

## 方法

- 基线 profile：`boot-work/profile-fixed.conf`（批次 2，二进制已启用运行时 waiter_task）。
- 生成两份临时 PRIV1，只改 `offset.selinux_enforcing`：
  1. `38261648` = `0x0247d390`（sysctl bootid 表项；`coolapk.md` §2.7.3 观察到这里被写会改变 boot_id）。
  2. `35684744` = `0x02208188`（报告结论中的真实 `random_boot_id_data`）。
- 二进制：批次 2 的 `build/native/lsprivilege`（未改代码）。
- 设备：iQOO Z10x，`6.1.145-android14-11-gfa939bde48aa`，CPU 对 6/7，单 tcp route，未加载 KernelSU。
- 每次运行前后读取 `/proc/sys/kernel/random/boot_id` 与 `/sys/fs/selinux/enforce`。

## 观察

| 运行 | 日志 W1 目标 | route 状态 | boot_id 前 | boot_id 后 | enforce 后 |
|---|---|---|---|---|---|
| run11 | `ffffff800247d390` | 多次 `status=0 clean=1/1 calls=1 success=1` | `9d7904fd-555b-4331-9ff7-d110c96e0a56` | 不变 | `1` |
| run13 | `ffffff8002208188` | 多次 `status=0 clean=1/1 calls=1 success=1` | `9d7904fd-555b-4331-9ff7-d110c96e0a56` | 不变 | `1` |

run12 用了十进制笔误（`0x02211f88`），不作为证据。所有诊断运行均无 panic。日志：`boot-work/run11-bootid-diag.log`、`run12-randombootid-diag.log`、`run13-randombootid-diag.log`。结束后已把原 profile（`profile-consumer.bin`）恢复回设备。

## 解释

- **观察**：两个候选 boot_id 目标下，PI route 仍报告 consumer 写入成功，但 boot_id 都不变。
- **推断（有界）**：rb-erase 写原语要么没发生，要么写入值/落点与我们指定的地址不对应。这与"写入有效、只是 `selinux_enforcing` 偏移错"不一致。
- **未知**：本机没有设备 vmlinux/BTF，未能把两个目标与真实符号静态对拍；boot_id 只在整轮结束后读取，不能排除一次瞬时写被随后恢复。
- **后果**：继续改另一个 `waiter->task` 字段（原批次 3）希望不大；写编码/树几何或竞态时序是更合理的下一个目标。本诊断不能证明具体哪一个错。

## 未做

未做 KernelSU、自动 root app、BROM/EDL，未改攻击代码。
