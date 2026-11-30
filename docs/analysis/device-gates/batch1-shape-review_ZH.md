# 批次 1 形状核对记录：consumer 改用 setpriority（2026-11-28）

英文版：[batch1-shape-review.md](batch1-shape-review.md)

## 身份

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`。
- 未提交的批次 1 工作树 diff SHA-256：`01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`。
- 基线：`boot-work/baseline/lsprivilege-before-batch1`，SHA-256 `03699bd8a6b77e2e2bde9b2010a7cee98125db79a6794560e1cc139e88cfcb1c`。
- 候选：同一 HEAD 加批次 1 后重建的 `build/native/lsprivilege`。

## `cmp_disasm.py` 输出

```
IDENTICAL owner_thread (69 instructions, strict)
LAYOUT-SHIFT waiter_thread: 917 instructions, 3 annotated address operands differ
DIFF consumer_thread: instruction count base=179 cur=165
LAYOUT-SHIFT run_main_route_threads: 413 instructions, 2 annotated address operands differ
LAYOUT-SHIFT do_kernel5_fake_lock_route: 173 instructions, 1 annotated address operands differ
IDENTICAL do_one_write (126 instructions, strict)
RESULT: FAIL
```

工具报 FAIL 是因为 `consumer_thread` 本来就要改，另有四个函数只有地址操作数漂移。按计划需要复核注解，本文件即为复核记录。

## 复核结论

1. **`consumer_thread`：预期差异，不变量保持。**
   - 基线栈帧 `sub sp, sp, #0xf0`，通过 `bl syscall@plt` 触发（sched_setattr wrapper）；错误路径 `printf@plt` 后 `exit@plt`。
   - 候选栈帧 `sub sp, sp, #0xe0`（少 16 字节，因为不再构造 `local_sched_attr`），通过 `bl setpriority@plt` 触发；错误路径仍是打印后退出，与旧 wrapper 的 `pr_error` 行为一致。
   - 两者调用顺序一致：`sched_setaffinity` → `sched_getcpu` → cpu 日志 → `usleep` → `consumer_calls` 自增 → `consumer_inflight=1` → 触发器 → 成功路径 `consumer_success` 自增 → `consumer_inflight=0` → nice 轮转 `(calls % 19)+1` → `max_calls` 退出。只有触发器系统调用不同。
   - futex 回退仍在源码与原位置。触发器失败时 wrapper 的 `pr_error` 宏会退出进程（旧 wrapper 同样如此，属既有行为），因此该路径本来就到不了回退；本批次未改变这一点。
2. **其余三个 LAYOUT-SHIFT**：指令数完全相同，只有带注释的绝对地址操作数因新增 `setpriority_tid` 函数导致后续代码整体位移；指令顺序与准备/回收相对顺序未变。
3. **`owner_thread`、`do_one_write`**：strict IDENTICAL，无变化。

## 结论

批次 1 diff 仅限 consumer 触发器及其 wrapper。严格形状比较无法对预期改动报 PASS，本复核记录说明差异可接受。设备行为仍未验证，必须由冷机真机门禁判断，不能用本记录替代。
