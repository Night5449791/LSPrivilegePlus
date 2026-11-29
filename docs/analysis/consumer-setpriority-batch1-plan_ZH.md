# Consumer 改用 setpriority — 批次 1 计划（2026-11-28）

英文版：[consumer-setpriority-batch1-plan.md](consumer-setpriority-batch1-plan.md)

## 当前状态与基线

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`。
- 基线二进制：`boot-work/baseline/lsprivilege-before-batch1`，SHA-256 `03699bd8a6b77e2e2bde9b2010a7cee98125db79a6794560e1cc139e88cfcb1c`。它由当前 HEAD 构建，但**不是**真机 PASS 基线（本设备尚无 route 产生过 verified write）；`cmp_disasm` 只作为形状守卫。
- 设备：iQOO Z10x V2445A，`uname -r = 6.1.145-android14-11-gfa939bde48aa`，build `PD2445B_A_15.0.21.0.W10.V000L1`，Android 15，SELinux Enforcing。
- Profile：本地 HOCON `boot-work/profile-fixed.conf`，物理几何修正为 `kernel_phys_load = kernel_phys_offset = 0x40000000`；生成的 PRIV1 为 `boot-work/profile-consumer.bin`，恢复了 `consumer_max_calls = 1 / consumer_burst_calls = 1`。
- 实测：run1/2/3 的 consumer 为 0，全部 `calls=0 success=0`；run4 恢复 consumer 为 1 后在 `tcp route enter` 后立即 kernel panic，bootreason `kernel_panic`，pstore 栈为 `rcu_boost_kthread → rt_mutex_adjust_prio_chain → _raw_spin_trylock → do_translation_fault`。
- 源码事实：`src/core/race/threads.cpp:134` 调用 `support::sched_setattr_tid()`；`src/core` 中没有任何 `setpriority`。历史报告 `coolapk.md` §2.5 明确指出：`sched_setattr` 被 SELinux 拦截返回 EPERM，但内核在 LSM 检查前已遍历 PI 链并触碰被覆盖的 waiter，正是 panic 来源。

## 目标与约束

目标：把 consumer 的竞态触发器从 `sched_setattr` 换成 `setpriority(PRIO_PROCESS, tid, nice)`，在不触发"SELinux 拒绝前先走 PI 链"这条 panic 路径的前提下完成 PI walk；本批次不改 fake waiter 的 `task` 值。

非目标：不改 `task` 指针、不改 fake waiter 布局、不改 route/wire/profile 格式、不新增 route、不做 Kotlin/UI/自动 root app、不动 `kernelsnitch/`、不动 `LegacyProfileConverter.kt`。

约束：保持竞态窗口内的语句顺序；不新增可变全局；零编译告警、零 clang-tidy findings；不改 consumer 触发器以外的行为；真机测试必须冷机、单 route、未加载 KernelSU，并归档；失败与成功同样归档。

## 改动清单

| 文件 | 改动 | 理由 |
|---|---|---|
| `src/core/support/decls.hpp` | 在 `sched_setattr_tid` 旁声明 `long setpriority_tid(int32_t tid, int32_t nice_value);` | 把系统调用保留在既有 support 边界内，且 host 可编译 |
| `src/core/support/util.cpp` | 用 `setpriority(PRIO_PROCESS, tid, nice_value)` 实现 `setpriority_tid()`，保留 `errno = 0` 与同格式错误日志 | 替换被 SELinux 拦截的触发器，不改变 wrapper 形状 |
| `src/core/race/threads.cpp` | 把第 134 行的 `sched_setattr_tid()` 换成 `setpriority_tid()`；保留 `FUTEX_LOCK_PI`/`FUTEX_UNLOCK_PI` 回退与 `consumer_success` 计数 | 落实报告的关键修复，保持竞态窗口语句顺序和清理路径 |

`sched_setattr_tid()` 本身保留不改，避免扩大批次。

## 数据流 / 控制流差异

```mermaid
sequenceDiagram
    participant O as owner 线程
    participant W as waiter 线程
    participant C as consumer 线程
    participant K as 内核 rtmutex
    Note over C,K: 批次 1 之前
    C->>K: sched_setattr(SCHED_BATCH, nice)
    K->>K: PI 链遍历（发生在 LSM 检查前）
    K-->>C: EPERM（SELinux）
    K->>K: 遍历踩到被覆盖的 waiter → panic 风险
    Note over C,K: 批次 1 之后
    C->>K: setpriority(PRIO_PROCESS, tid, nice)
    K->>K: PI 链遍历
    K-->>C: 0 或 errno；回退逻辑不变
    K->>K: 不再有 EPERM-before-walk 路径
```

不变量：`consumer_go` 时序、`consumer_inflight` 置位/清零、`consumer_calls` 计数、nice 轮转 `(calls % 19) + 1`、futex 回退全部保持原顺序；只替换发起 nice 变更的系统调用。

## 兼容性与回退

不改 PRIV1 v2、Kotlin/Native 字段表、route catalog、profile schema 与设备 profile 文件。回退只需还原上述三个文件。`ExploitSession` 不新增状态；wrapper 仍返回 `long`。失败仍按既有 route dirty/clean 语义处理。

## 验证矩阵

| 批次 | 命令 | 期望 |
|---|---|---|
| 主机 | `make -C src native-host-tests` | 全部通过；本改动符号无 host stub，无需新增测试 |
| 构建 | `ANDROID_NDK_HOME=... make -C src lsprivilege` | 退出 0，零告警 |
| 静态 | `make -C src lint-tidy` | 0 findings |
| 形状 | `python3 tools/cmp_disasm.py boot-work/baseline/lsprivilege-before-batch1 build/native/lsprivilege` | 6 个强制函数 `IDENTICAL (strict)`；consumer 预期仅系统调用 wrapper 调用不同，若报告差异需记录复核结论 |
| 真机门禁 | 冷机、单 tcp route、CPU 对 6/7、KernelSU 未加载、`--load-prebuilt-profile profile-consumer.bin`；≥2 次 | 无 panic；日志到达 `route_done status=0 clean=1/1`；记录是否出现 `verified write`。panic 必须报告而非隐藏 |
| 归档 | 设备 `Download/lsprivilege-debug-log/<时间>/` 与本地 `boot-work/run<N>.log`、panic 时 pstore | 记录 commit、uname、uptime、日志名与结果，另写门禁记录 |

`KERNEL-PANIC-01` 归因纪律：单次 panic 不能证明由本改动引起；需同构建复现、冷机复跑与栈证据。

## 明确保留

不动：`kernelsnitch/`、`LegacyProfileConverter.kt`、`profile/binary.cpp` 字段表与 PRIV1 v2 版本、`RouteKind`/`kRouteCatalog`、frontend/backend 组件、`PayloadPage` 与 `put32/put64`、session singleton 与 `g_direct_map_end`、所有 waiter/payload 偏移、`arm_sequence`/`hold` 语义、v1 转换路径。`sched_setattr_tid()` 保留定义以兼容其它调用。

## 进度

- [x] 用户批准批次 1（2026-11-28）
- [x] 设计与计划文档
- [x] 实现 `setpriority_tid()` 并切换 consumer 调用
- [x] 主机测试（已构建的 13 项全通过；完整目标被 x86_64 无法汇编 AArch64 `yield` 阻断）、NDK 构建（零告警）、clang-tidy（用户代码零 findings）
- [x] `cmp_disasm` 形状检查（严格 FAIL 属预期；复核见 `device-gates/batch1-shape-review.md`）
- [x] 冷机真机门禁：run5 完整，run6/7 被 adb 截断；已在 `device-gates/batch1-iqoo-z10x.md` 记为 FAIL
- [ ] 决定是否需要批次 2（fake waiter `task`）
