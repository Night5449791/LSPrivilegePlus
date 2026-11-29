英文版：[write-primitive-diagnostic-plan.md](write-primitive-diagnostic-plan.md)

# 写原语诊断批次计划（2026-11-29）

## 当前状态与基线

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`；批次 1/2 是未提交源码 diff（合计 SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`）。
- 基线二进制：`boot-work/baseline/lsprivilege-after-batch2`，SHA-256 `40e34cfeef2b4c3890f41677c1067b7c3ac444beb04d8a79f795fd9a59219b05`。
- 设备：iQOO Z10x V2445A，`6.1.145-android14-11-gfa939bde48aa`，adb shell uid 2000，CPU 对 6/7，单 `tcp_zerocopy`，未加载 KernelSU。
- 证据链：批次 1 消除 sched_setattr panic 并首次得到 verified PI route；批次 2 把 on-stack waiter 的 task 改成运行时地址；boot_id 重定向诊断与时序/CPU 调参都未产生可观察内核写入。当前没有任何日志打印 rb-erase 原语实际算出的写地址/值。
- 用户于 2026-11-29 批准继续。

## 目标与约束

目标：在每次写尝试中打印一行 rb-erase 写三元组与构造对象地址，使真机运行能区分"原语从未写入"和"写到了错误位置/值"。

非目标：不改 rb-erase 三元组本身、不改 waiter/task 处理、不改 profile/wire/Kotlin、不新增 route、不做 KernelSU/自动 root app、不改竞态窗口顺序。

约束：日志必须在 race 线程创建前的 `prepare_skb_payload()` 中输出；PI 窗口内不得新增日志或分配；零编译告警、零 clang-tidy findings；六个 `cmp_disasm` 函数必须逐字节一致（本改动不触及它们）。

## 改动清单

| 文件 | 改动 | 理由 |
|---|---|---|
| `src/core/support/util.cpp` | 在 `payload_write_layout()` 算出 `write_pc/write_right/write_left` 之后加一行 `pr_info`，打印 `pc`、`right`、`left`、`fake_task`、`fake_lock`、`base` 和请求中的 W1 目标 | 这是写三元组唯一存在的位置，且在线程创建前执行 |

其它源文件不改：`decls.hpp`、`ops.*`、`threads.cpp`、`tcp_zerocopy_route.cpp`、backend 均不动。

## 数据流 / 控制流差异

权威 Mermaid 图见英文版。要点：唯一新增行为是在 `run_main_route_threads()` 之前多一行格式化日志；写值、偏移、对象布局与竞态窗口语句顺序全部不变。

## 兼容性与回退

PRIV1 v2、Kotlin/字段表、route catalog、profile schema 与设备 profile 均不动。回退为 `util.cpp` 一行还原。六个形状守卫函数期望 strict IDENTICAL；若 `do_one_write` 漂移，必须停批调查。

## 验证矩阵

主机：`make -C src native-host-tests`（13 项通过，完整目标被 x86_64 无法汇编 `yield` 阻断）；构建：`ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` 退出 0、零告警；静态：`make -C src lint-tidy` 零 findings；形状：对 `baseline/lsprivilege-after-batch2` 跑 `cmp_disasm`，六函数须 strict IDENTICAL，否则停批；真机：冷机、CPU 6/7、单 route、批次 2 profile、KernelSU 未加载，1–2 次运行，出现新 `write primitive pc=... right=... left=...` 行，设备在线无 panic；归档：本地 `boot-work/run<N>-diag.log` 与运行前后 enforce/boot_id，写诊断记录。

## 明确保留

不动批次 1/2 代码、`kernelsnitch/`、`LegacyProfileConverter.kt`、PRIV1 v2 与双侧字段表、`RouteKind`/`kRouteCatalog`、`PayloadPage` 与 `put32/put64`、session 单例与 `g_direct_map_end`、所有 waiter/payload 偏移、v1 转换路径，以及 PI 窗口内每条语句。

## 进度

- [x] 用户批准（2026-11-29）
- [x] 计划文档
- [ ] 在 `util.cpp` 加一行日志
- [ ] 主机测试、NDK 构建、clang-tidy、`cmp_disasm`
- [ ] 冷机诊断运行与归档
- [ ] 根据观察到的三元组决定真正修复
