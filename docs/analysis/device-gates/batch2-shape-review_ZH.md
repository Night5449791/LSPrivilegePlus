英文版：[batch2-shape-review.md](batch2-shape-review.md)

# 批次 2 形状核对记录：fake waiter task（2026-11-29）

## 身份

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`。
- 未提交的工作树 diff SHA-256（批次 1 + 批次 2）：`6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`。
- 基线：`boot-work/baseline/lsprivilege-after-batch1`，SHA-256 `3974baf374ebf81267e712a8a2e854ed16facbda9ecdb6b6c7dd8e63b9ee7165`。
- 候选：批次 2 重建的 `build/native/lsprivilege`。

## `cmp_disasm.py` 输出

```
IDENTICAL owner_thread (69 instructions, strict)
DIFF waiter_thread: instruction count base=917 cur=935
IDENTICAL consumer_thread (165 instructions, strict)
DIFF run_main_route_threads: instruction count base=413 cur=414
LAYOUT-SHIFT do_kernel5_fake_lock_route: 173 instructions, 1 annotated address operands differ
LAYOUT-SHIFT do_one_write: 126 instructions, 1 annotated address operands differ
RESULT: FAIL
```

## 复核结论

1. **`waiter_thread`：预期差异。** 多出的指令组执行两次 `perf_find_task()`、一致性/direct-map 校验，以及在 `waiter_ready` 前写入/清零 `race->waiter_task`。`waiter_ready` 之后没有新增 syscall 或分配，PI futex 调用顺序不变。
2. **`run_main_route_threads`：多一条指令。** 去掉绝对地址与立即数后，唯一新增指令是 `str xzr, [x19, ...]`，即 `PiRace::reset()` 中对新 atomic `waiter_task` 的清零；其余差异是 `PiRace` 布局变大带来的地址/符号名注释变化。线程启动/汇合与状态处理顺序未变。
3. **`do_kernel5_fake_lock_route`、`do_one_write`：仅 LAYOUT-SHIFT。** 指令数不变，只有一个带注释的地址操作数因代码体积变化而移动；准备/窗口/回收顺序未变。
4. **`owner_thread`、`consumer_thread`：strict IDENTICAL。** 以批次 1 二进制为基线，正确隔离了批次 1 的 consumer 改动。

## 结论

所有差异都能由预期的运行时取址及其 reset 清零解释，未发现攻击代码与资源准备/回收之间的顺序变化。严格 FAIL 属预期，因为 waiter 线程本来就要改。本记录不是设备验证；设备结果见批次 2 门禁。
