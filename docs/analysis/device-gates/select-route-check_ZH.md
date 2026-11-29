英文版：[select-route-check.md](select-route-check.md)

# 检查：select_stack 路由 waiter_shift=1（2026-11-29）

## 问题

`coolapk.md` §4.1.1 建议调 PSELECT_SHIFT；其 consumer 修复后，shift=1 是唯一不崩的值。LSPrivilege 的对应控制是 `route.select_stack.waiter_shift`。

## 方法

- 纯数据 profile：`boot-work/profile-select.conf` / `profile-select.bin`，偏移与物理几何不变，主路由由 `tcp_zerocopy` 改为 `select_stack`，`waiter_shift=1`、`compact_waiter=1`、`enter_delay_us=50000`、`timeout_us=200000`，consumer 1/1，`fallback=none`。
- PRIV1 header middleware=2，用 `boot-work/hocon_to_priv1_select.py` 生成。
- 二进制：干净的批次 2 构建（无诊断代码）。冷机、CPU 对 6/7、未加载 KernelSU。
- 日志：`boot-work/run23-select-shift1.log`。

## 结果

- native 接受 select 路由，打印 `pselect route setup shift=1 ... out0=ffffff800245bd88`，并多次 `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`。
- W1 仍失败：`enforce` 仍为 `1`，`Write 1 failed`，无 root/handoff。
- 无 panic，设备在线。早前一份缺 route 节、shift=0 的错误 profile 导致重启，不作为证据。
- 设备已恢复 `profile-consumer.bin`。

## 解释

**观察**：报告的 shift=1 值在 LSPrivilege select 路由可用，且产生与 tcp 相同的 route 层成功。
**推断**：W1 剩余失败不是 tcp 路由或 `waiter_shift=1` 特有的。
**未知**：报告建议的 4–8 未扫；LSPrivilege 提取器文档给出的有效范围是 0–3，不能直接类比 preload 实现。

## 后果

连同 `random-kmalloc-caches-check.md`、`bootid-retarget-diagnostic.md`、`timing-tuning-diagnostic.md` 与批次 1/2 门禁，报告提出的所有具体下一步都已在这台设备上验证或排除。LSPrivilege 和报告的假设都未产出 root。继续盲调没有依据，需要设备内核源码/BTF 或换漏洞。
