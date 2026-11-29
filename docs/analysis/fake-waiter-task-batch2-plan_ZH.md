英文版：[fake-waiter-task-batch2-plan.md](fake-waiter-task-batch2-plan.md)

# Fake waiter task 运行时解析 — 批次 2 计划（2026-11-29）

## 当前状态与基线

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`。批次 1 仍是未提交的三文件 diff（SHA-256 `01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`）。
- 批次 1 二进制快照：`boot-work/baseline/lsprivilege-after-batch1`，SHA-256 `3974baf374ebf81267e712a8a2e854ed16facbda9ecdb6b6c7dd8e63b9ee7165`。它是 `cmp_disasm` 主基线；但它不是真机 PASS 基线（W1 失败），形状比较只是守卫，不是正确性证明。
- 批次 1 门禁 `device-gates/batch1-iqoo-z10x.md`：iQOO Z10x V2445A，`uname -r = 6.1.145-android14-11-gfa939bde48aa`，adb shell uid 2000，CPU 对 6/7，单 `tcp_zerocopy` 路由，KernelSU 未加载。两次完整冷机 run5/run8 均到达 `route_done status=0 clean=1/1 calls=1 success=1` 且无 panic，但 W1 仍失败（`enforce=1`、`Write 1 failed`），无 root、无 handoff。
- 未证实的候选原因：`waiter->task` 仍是 `slide_init_task()`，`init_task->pi_blocked_on` 为 NULL，PI 链在抵达 `selinux_enforcing` 前断掉（`coolapk.md` §4.1.2）。
- TCP 路由写入的 on-stack waiter `task` 字段在 `src/core/route/tcp_zerocopy_route.cpp:266`（`zc[0x28]`）。喷页 fake waiter（`src/core/support/util.cpp:379`）在 race 线程创建前构造，本批次无法使用 waiter 线程自己的地址。
- L 级改动，用户已于 2026-11-28 批准批次 2。

## 目标与约束

目标：把 on-stack waiter 的 `task` 从写死的 init_task 改为 waiter 线程运行时的 `task_struct` 地址，并在 PI 窗口外解析，使 PI 链能沿非空 `pi_blocked_on` 走到构造的重链并命中 W1 写入。

非目标：不改触发器（批次 1 的 `setpriority_tid()` 保留）、不改喷页 fake waiter、不改 waiter 布局、不改 wire/profile/Kotlin、不新增 route、不动 Kotlin/UI、`kernelsnitch/`、`LegacyProfileConverter.kt`、W2/W3/handoff。

约束：解析必须在 `waiter_ready.store(1)` 之前完成；PI 窗口内不新增 perf/mmap/分配/syscall；不新增可变全局（值放 session 拥有的 `PiRace`）；失败必须具名拒绝，绝不静默回退 init_task；零编译告警、零 clang-tidy findings；保持竞态窗口与清理语句顺序；真机冷机、单 route、未加载 KernelSU、≥2 次完整运行，失败同样归档。

## 改动清单

| 文件 | 改动 | 理由 |
|---|---|---|
| `src/core/race/pi_race.h` | 新增 `std::atomic<uintptr_t> waiter_task;`，注明由 waiter 线程在 `waiter_ready` 前单写、TCP route 读取、`reset()` 清零 | 通过既有 session 拥有的 race 对象传递，不新增全局 |
| `src/core/race/pi_race.cpp` | `reset()` 中在 `waiter_tid` 旁清零 `waiter_task` | 防止沿用上一轮地址 |
| `src/core/race/threads.cpp` | `waiter_thread()` 在 `disable_rseq_for_thread()` 之后、`FUTEX_LOCK_PI`/`waiter_ready` 之前调用两次 `attack::perf_find_task()`，要求投票一致且 `in_direct_map()`，写入 `race->waiter_task`；失败具名告警并写 0 | 在 PI 窗口外解析被阻塞线程自己的 task_struct，失败闭合 |
| `src/core/route/tcp_zerocopy_route.cpp` | 第 266 行 `slide_init_task()` 改为 `race->waiter_task.load()`，并打印在 `tcp route enter`；为 0 时在 `punch_go.store(1)` 前用新 step 码具名失败 | 这是 PI 链解引用的 `zc[0x28]` 字段 |
| `src/core/support/util.cpp` | 本批次不改 | 喷页 fake waiter 在 race 线程存在前构造；改用主线程 perf 结果未证实，记为已知限制 |
| 证据：`boot-work/baseline/lsprivilege-after-batch1` | 记录上述快照 | 批次 2 主形状基线 |

复用 `attack/ops.cpp` 的 `attack::perf_find_task()` 与 `attack/ops.hpp` 的 `in_direct_map()`，不新增符号，host stub 无需改。

## 数据流 / 控制流差异

权威 Mermaid 图见英文版。要点：改前 `zc[0x28] = init_task` 导致 `pi_blocked_on == NULL`、遍历立即停止；改后为 `task->pi_blocked_on → 被覆盖 waiter → fake_lock → fake_task.pi_waiters（构造为空树）→ rb 重链写入 selinux_enforcing`。其余 `zc` 字、喷页字节、写入值与目标不变；解析在 `waiter_ready` 前完成，PI 窗口内不新增分配/perf/阻塞日志。

## 兼容性与回退

PRIV1 v2、双侧字段表、Kotlin、route catalog、profile 均不动；不新增 `ExploitSession` 字段。回退为四文件还原，还原后二进制须匹配批次 1 形状守卫。解析失败是具名 route 失败，不是静默 init_task 回退。

## 验证矩阵

主机：13 个可构建测试通过（完整目标仍被 x86_64 无法汇编 `yield` 阻断）；构建：`ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` 退出 0、零告警；静态：`make -C src lint-tidy` 用户代码零 findings；形状：对 `baseline/lsprivilege-after-batch1` 跑 `cmp_disasm`，`owner_thread`/`do_one_write` 期望 strict IDENTICAL，`waiter_thread` 为预期差异，其余仅复核过的地址漂移，另写 `device-gates/batch2-shape-review.md`；真机：冷机、CPU 6/7、单 tcp route、KernelSU 未加载、两次完整运行，新增窄判据是 `tcp route enter ... task=<非 init_task>`、W1 后 `enforce 1→0`、`Write 1 complete`，完整 PASS 还需 `child is root!`/`exploit complete`/`KernelSU ready` 且无 panic。日志按设备 `Download/lsprivilege-debug-log/<时间>/` 与本地 `boot-work/run<N>-batch2.log` 归档，panic 附 pstore。`KERNEL-PANIC-01`：单次 panic 不归因，需同构建复现 + 冷机复跑 + 栈证据。

## 明确保留

不动 `kernelsnitch/`、`LegacyProfileConverter.kt`、PRIV1 v2 与双侧字段表、`RouteKind`/`kRouteCatalog`、frontend/backend、`PayloadPage` 与 `put32/put64`、session 单例与 `g_direct_map_end`、所有 waiter/payload 偏移、批次 1 的 `setpriority_tid()` 与 `sched_setattr_tid()`、喷页字节、v1 转换路径。

## 进度

- [x] 用户批准批次 2（2026-11-28）
- [x] 只读调研与计划文档（2026-11-29）
- [x] 基线快照记录
- [x] 实现四个文件
- [x] 主机测试（13 项通过；完整目标被 x86_64 无法汇编 AArch64 `yield` 阻断）、NDK 构建（零告警）、clang-tidy（零 findings）
- [x] `cmp_disasm` 形状核对与复核记录（`device-gates/batch2-shape-review.md`）
- [x] 冷机真机门禁：run9/run10 完整、无 panic；已在 `device-gates/batch2-iqoo-z10x.md` 记为 FAIL
- [ ] 决定喷页 fake waiter 是否需要后续批次
