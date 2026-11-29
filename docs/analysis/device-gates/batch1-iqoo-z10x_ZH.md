# 真机门禁：批次 1 consumer 改用 setpriority（tcp），FAIL（2026-11-28）

英文版：[batch1-iqoo-z10x.md](batch1-iqoo-z10x.md)

## 设备与入口

- 机型/build：iQOO Z10x V2445A，`PD2445B_A_15.0.21.0.W10.V000L1`。
- `uname -r`：`6.1.145-android14-11-gfa939bde48aa`。
- 入口：adb shell uid 2000，`attr=u:r:shell:s0`，SELinux Enforcing，Seccomp filters 0，未加载 KernelSU。
- 二进制：HEAD `d1dbb2dd` 的批次 1 构建，工作树 diff SHA-256 `01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`。
- Profile：`boot-work/profile-consumer.bin`，PRIV1 v2，consumer 1/1，CPU 对 6/7，`kernel_phys_load = kernel_phys_offset = 0x40000000`，单 `tcp_zerocopy` 路由，`fallback=none`。

## 结果

- 批次 1 消除了 panic：三次冷机运行（run5/6/7）都完成 PI route，无 kernel panic、无重启；pstore 无新的 `rt_mutex_adjust_prio_chain` Oops。批次 1 前，consumer 1/1 的 run4 在第一次 route 就 panic。
- route 现在能产生写入：run5/6/7 多次达到 `tcp route done=1 calls=1 success=1 status=0 clean=1/1 step=0 errno=0` 与 `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`。这是本设备首次观察到成功的 PI route。
- W1 仍失败：`victim::verify_selinux_stage` 读 `/sys/fs/selinux/enforce` 仍为 `1`，native 报 `Write 1 failed`。没有 `SELinux permissive`、没有 `child is root!`、没有 `exploit complete`、没有 KernelSU handoff。
- run5 与 run8 是两次完整的冷机运行。run8 出现 12 次 `route_done status=0 clean=1/1`，仍以 `Write 1 failed` 结束；无 panic，设备保持在线。run6/7 被截断的原因是操作者在重启后拔掉了 USB 线（操作者说明），不是内核故障，不作为 PASS 依据。
- 判定：**FAIL**（未取得 root），但批次 1 的窄目标已达成：消除 sched_setattr panic 路径，并使 PI route 首次产生成功写入。

## 日志

- 本地：`boot-work/run5-batch1.log`、`run5-batch1.clean.log`、`run6-batch1.log`、`run7-batch1.log`、`run8-batch1.log`。
- 设备 dump 尝试：`Download/lsprivilege-debug-log/batch1-cli` 当时因 `/sdcard/Download` 不存在而创建失败；console 日志为权威记录。
- 批次 1 前 panic 证据：`boot-work/pstore-run4.txt`（`rt_mutex_adjust_prio_chain → do_translation_fault`，bootreason `kernel_panic`）。

## 改动说明

仅在 `race/threads.cpp` 的 consumer 触发点用 `support::setpriority_tid()` 替换 `support::sched_setattr_tid()`。nice 轮转、inflight/计数、`max_calls` 退出、futex 回退顺序不变。wire/profile/Kotlin 契约未动。

## 已执行的验证

- `make -C src native-host-tests`：目标在 `tcp_zerocopy_route_test` 停止，因为宿主 x86_64 无法汇编 AArch64 的 `yield` 指令。这是环境限制，不是源码失败。已构建出的 13 个 host 测试全部执行并通过。
- `ANDROID_NDK_HOME=... make -C src lsprivilege`：退出 0，零编译告警。
- `make -C src lint-tidy`：退出 0，用户代码零 findings。
- `tools/cmp_disasm.py`：严格 FAIL，因为 `consumer_thread` 本来就是要改；另有四处 LAYOUT-SHIFT 仅地址操作数不同。复核见 `batch1-shape-review.md` / `_ZH.md`。

## 未做 / 未知

- run5 之后没有第二次完整捕获的冷机运行；run6/7 被 adb 截断。
- 成功的 route 写入为何没有清掉 `/sys/fs/selinux/enforce` 尚未确定。候选原因：fake waiter 的 `task` 仍指向 `init_task` 且其 `pi_blocked_on` 为 NULL，导致 PI 链写入没有落到 `selinux_enforcing`。这属于批次 2 范围，此处未证实。
- 未做 KernelSU 模块加载、自动 root app、BROM/EDL。
