英文版：[batch2-iqoo-z10x.md](batch2-iqoo-z10x.md)

# 真机门禁：批次 2 fake waiter task（tcp），FAIL（2026-11-29）

## 设备与入口

- 机型/build：iQOO Z10x V2445A，`PD2445B_A_15.0.21.0.W10.V000L1`。
- `uname -r`：`6.1.145-android14-11-gfa939bde48aa`。
- 入口：adb shell uid 2000，SELinux Enforcing，Seccomp filters 0，未加载 KernelSU。
- 二进制：HEAD `d1dbb2dd` 的批次 2 构建，工作树 diff SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`。
- Profile：与批次 1 相同 `boot-work/profile-consumer.bin`（CPU 对 6/7、consumer 1/1、单 `tcp_zerocopy`、`fallback=none`）。

## 结果

- 运行时取址成功：每次 W1 尝试都打印 `waiter task discovered=0xffffff80...`，`tcp route enter ... task=0xffffff80...` 均为非 init_task 值（如 `ffffff8021fb8000`、`ffffff8020f83f00`）。没有出现 `waiter task discovery refused`。
- route 行为与批次 1 相同：反复出现 `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`。
- W1 仍失败：`/sys/fs/selinux/enforce` 仍为 `1`，native 报 `Write 1 failed`。没有 `SELinux permissive`、`child is root!`、`exploit complete` 或 KernelSU handoff。
- 两次完整冷机运行（run9、run10），全程 USB 未拔线；均无 panic，设备运行正常。
- 判定：**FAIL**（未取得 root）。批次 2 的窄目标（在 `zc[0x28]` 使用运行时 task 地址）已达成，但 W1 写入仍未生效。

## 日志

- 本地：`boot-work/run9-batch2.log`、`run10-batch2.log`。
- CLI 运行未重建设备 dump 目录；console 日志为权威记录。
- 无新的 pstore Oops；本批次未触发 `KERNEL-PANIC-01`。

## 改动说明

on-stack waiter 的 `waiter->task` 现在来自 `PiRace::waiter_task`：在 `waiter_ready` 前由两次一致的 `perf_find_task()` 采样解析，经 `in_direct_map()` 校验，失败闭合为 0；`PiRace::reset()` 清零。`support/util.cpp` 的喷页 fake waiter 有意保留 `slide_init_task()`（计划中已记录的开放决策）。

## 已执行的验证

- 主机：13 个可构建测试通过；完整目标被 x86_64 无法汇编 AArch64 `yield` 阻断（环境限制）。
- 构建：`ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` 退出 0，零告警。
- 静态：`make -C src lint-tidy` 退出 0，用户代码零 findings。
- 形状：`cmp_disasm` 严格 FAIL 属预期；四处差异已在 `batch2-shape-review.md` / `_ZH.md` 复核。

## 未做 / 未知

- 未做 KernelSU 模块加载、自动 root app、BROM/EDL。
- W1 仍失败的原因未确定。候选：（a）喷页 fake waiter 仍用 init_task；（b）perf 采到的 task 不是 `pi_blocked_on` 指向被覆盖 waiter 的那个线程；（c）PI 链走到构造重链但写入值/落点仍未命中 `selinux_enforcing`。门禁未证实任何一项。
- `perf_find_task()` 的结果未与 `/proc/self/task/<tid>` 独立比对；只做了两票一致与 direct-map 校验。
