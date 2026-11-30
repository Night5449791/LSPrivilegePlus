英文版：[select-stack-btf-layout.md](select-stack-btf-layout.md)

# 真机门禁：select_stack BTF word 表对齐（2026-11-29），FAIL

## 设备与入口

- 机型/build：iQOO Z10x V2445A，`PD2445B_A_15.0.21.0.W10.V000L1`。
- `uname -r`：`6.1.145-android14-11-gfa939bde48aa`。
- 入口：adb shell uid 2000，SELinux Enforcing，Seccomp filters 0，未加载 KernelSU。
- 二进制：BTF word 表批次，工作树 diff SHA-256 `3f68b1c7bf1ce86a3c3d05ee27cc91ed86ac13fb9ca6042cab40fd76d4c44d60`。
- Profile：`profile-select.bin`（`waiter_shift=1`、`compact_waiter=1`、单 `select_stack`、`fallback=none`），CPU 对 6/7。

## 结果

- 紧凑 waiter word 表由 tokay 索引 2/5/8/9/10/12 改为 BTF 的 0/3/6/7/8/10。setup 日志确认落位符合预期：`in1=<值>`、`in2=0`、`in3=<目标>`、`in4=<值>`、`out0=0`、`out1=<目标>`、`out2=<fake_task>`、`out3=<fake_lock>`、`out4=<prio>`、`ex0=0`、`ex1=0`。
- route 仍达到 `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`。
- W1 仍失败：`/sys/fs/selinux/enforce` 仍为 `1`，`Write 1 failed`；没有 `child is root!`、没有 `exploit complete`、没有 KernelSU handoff。
- run25 在新布局下把 W1 目标重定向到 boot_id（`0x0247d390`）：运行前后 boot_id 不变，无 panic。写原语仍未产生可观察内核写入。
- 两次冷机运行（run24、run25），无 panic，设备在线。原 `profile-consumer.bin` 已恢复。

## 已执行的验证

- 主机：13 项可构建测试通过；完整目标被 x86_64 无法汇编 AArch64 `yield` 阻断（环境限制）。
- 构建：NDK 构建退出 0，零告警。
- 静态：用户代码零 findings。
- 形状：对批次 2 基线跑 `cmp_disasm` 返回 PASS，带已复核的 LAYOUT-SHIFT；注意六函数不含 select route 函数，只是部分守卫。

## 解释

- **观察**：报告的 BTF waiter 布局现已在 on-stack fd_set word 中精确复现，但结果未变。
- **推断（有界）**：W1 失败不是 tokay 与 BTF word 偏移造成的。结合 boot_id 诊断、off-by-8 检查、时序/CPU 扫描以及被排除的 `RANDOM_KMALLOC_CACHES` 假设，`coolapk.md` 已没有剩余假设能解释失败。
- **未知**：设备厂商 rtmutex 补丁行为、该内核 rb-erase 实际写入语义、以及 vivo 额外安全模块（`vr`、`mem_hooks`、`smpu_hook_v1`、`vivo_rms`）均未验证。

## 判定

**FAIL**（未取得 root）。不再有依据继续盲改攻击代码。下一步需要设备内核源码/BTF 或换漏洞。
