英文版：[write-primitive-diagnostic.md](write-primitive-diagnostic.md)

# 诊断：写原语三元组（2026-11-29）

## 目的

抓取 `prepare_skb_payload()` 实际算出的 rb-erase 写三元组，并测试写入落点是 `target` 还是 `target-8`。

## 方法与证据

- 临时在 `prepare_skb_payload()` 的 `payload_write_layout()` 之后加一行 `pr_info`，第二步又在 consumer idle 后直接读 `request->target`。随后两处都已撤回，源码回到批次 2 状态（`diff SHA-256 6a3c36f4…`，二进制 SHA-256 `40e34cfe…`）。
- 冷机运行、批次 2 profile、干净二进制：
  - run18（`run18-diag-write.log`）打印如 `write primitive pc=ffffff800245bd80 right=ffffff801c898100 left=0 base=ffffff801c898000 ... target=ffffff800245bd88`。即 `pc=target-8`、`right=base+0x100`、`left=0`；W1 仍失败，无 panic。
  - run19（`run19-bootid8-diag.log`）把 profile target 设为 boot_id+8，使 `pc` 等于 boot_id；boot_id 不变，off-by-8 假设被排除。
  - run20（`run20-postread-diag.log`）在 consumer idle 后直接读 `request->target` 引发 kernel panic（`rt_mutex_adjust_prio_chain` Oops）并重启；读取动作扰动了仍在运行的 PI 链，未得到目标值。
  - run21（`run21-settle.log`）把 `w1_settle_us` 从 100ms 增至 1000ms，干净二进制，W1 仍失败，延长等待无效。
  - 更早 boot_id 重定向 run11/run13 也显示 boot_id 不变。

## 解释

- **观察**：算出的三元组与预期布局一致（`pc=target-8`、值指针 `base+0x100`），但在 `target` 与 `target-8` 都看不到可观察写入。
- **推断（有界）**：失败不能用简单的目标 off-by-8 或写后等待时间解释。post-read panic 表明 route 报告成功后内核 PI 链仍在运行，因此 route 层 `success=1` 不代表内核写已完成。
- **未知**：本机没有设备 vmlinux/BTF，无法确认 `selinux_enforcing=0x0245bd88`、紧凑 waiter 几何或厂商 rtmutex 补丁行为；rb-erase 序列中具体哪一步失败仍未确定。

## 后果

现有证据不支持继续盲目改攻击代码。下一步应先取得设备内核符号/BTF（或从 boot.img 提取 vmlinux），验证目标偏移与 waiter 几何，再决定是否开新代码批次。本诊断不证明任何具体改动能修复 W1。
