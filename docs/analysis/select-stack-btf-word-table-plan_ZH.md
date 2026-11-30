英文版：[select-stack-btf-word-table-plan.md](select-stack-btf-word-table-plan.md)

# Select stack 紧凑 waiter BTF word 表对齐计划（2026-11-29）

## 当前状态与基线

- 分支 `main`，HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`；批次 1/2 是未提交 diff（SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`），诊断插桩已全部移除。
- 基线：`boot-work/baseline/lsprivilege-after-batch2`（工作区根目录，仓库外），SHA-256 `40e34cfeef2b4c3890f41677c1067b7c3ac444beb04d8a79f795fd9a59219b05`。只是形状守卫，不是真机 PASS 基线。
- `coolapk.md` §2.6 记录本机 BTF waiter 偏移 0/24/48/56/64/80 → 本地 word 0/3/6/7/8/10，`compact_waiter=1`、`pselect_waiter_shift=1`。喷页 payload 已按这些字节偏移写入（`util.cpp` `W0+0x00/0x18/0x30/0x38/0x40/0x50`）。
- on-stack 紧凑表 `select_stack_route.cpp:310-322` 仍用报告明确否定的 tokay word 2/3/4/5/6/7/8/9/10/11/12；`waiter_shift=1` 时 task 落在全局 word 9，而报告修正值是 7。run23 用 `profile-select.bin` 到达 `route_done status=0 clean=1/1`，但 W1 失败（`enforce=1`、`Write 1 failed`），见 `device-gates/select-route-check.md`。
- L 级，用户 2026-11-29 批准。

## 目标与约束

目标：把紧凑 waiter 的每个 word 索引减 2，使 on-stack 表与报告 BTF 布局一致，保持 `waiter_shift=1`，冷机验证 W1 是否开始写入。

非目标：不改非 compact（6.6）分支、喷页 payload、触发器/waiter task、profile/wire/Kotlin、不新增 route、不改 NFDS、不做 KernelSU/自动 root app、不动 `kernelsnitch/`/`LegacyProfileConverter.kt`。

约束：`PSELECT_ROUTE_NFDS=320` 提供全局 word 0–14，新表 shift=1 使用 1–11，容量足够；不新增可变全局；PI 窗口内不加日志/分配；零编译告警、零 clang-tidy findings；word 放不下时具名失败；至少两次完整冷机运行，失败同样归档。

## 改动清单

| 文件 | 改动 | 理由 |
|---|---|---|
| `src/core/route/select_stack_route.cpp:310-322` | 紧凑 `words[]` 索引 `{2,3,4,5,6,7,8,9,10,11,12}` → `{0,1,2,3,4,5,6,7,8,9,10}`，保留 name/value/顺序 | 让 on-stack waiter 字段与喷页 payload 已用的 BTF 布局一致 |
| `src/core/route/select_stack_route.cpp:387-400` | `pselect route setup` 日志扩展为打印 `in1/in2/in4`、`out1/out2/out4`、`ex0/ex1` | 让字段落位可在日志中核验 |
| `src/core/route/select_stack_route.cpp:232-246` | 统计成功放置的 word；不足 11 个时在 `prepare()` 具名失败，不用残缺 waiter 继续 | 新 local word 0 在 `waiter_shift<1` 时非法，防止静默损坏 |
| 计划/门禁文档 | 本节与真机门禁记录 | L 级流程要求 |

## 数据流 / 控制流差异

权威 Mermaid 图见英文版。要点：所有本地索引减 2，值与写入顺序不变；`consumer_go` 握手、重试阶梯、`prepare → execute → disarm → destroy`、PI 窗口语句、喷页字节、写值与目标全部不变。只有 fd_set word 索引、诊断与放置检查变化。

## 兼容性与回退

PRIV1 v2、字段表、Kotlin、route catalog、profile schema 与设备 profile 均不改；`profile-select.bin` 保持 `waiter_shift=1`，不改 shift。回退为还原 `select_stack_route.cpp`，重建后须匹配批次 2 形状基线。22 个已发布 6.1 profile 是预期受益对象，但未经真机不得标 supported。

## 验证矩阵

主机：13 项可构建测试通过（完整目标仍被 x86_64 无法汇编 `yield` 阻断）；构建：`ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` 退出 0、零告警；静态：`make -C src lint-tidy` 零 findings；形状：对 batch2 基线跑 `cmp_disasm`，六函数保持已复核状态，任何新差异停批（脚本没有 select route 目标，只是部分守卫）；真机：冷机、CPU 6/7、单 select route、`profile-select.bin`、KernelSU 未加载、≥2 次完整运行，日志显示 BTF 落位（`in1=fake_right`、`in4=pi_pc`、`out2=fake_task`、`out3=fake_lock`），窄判据 `enforce 1→0`，完整 PASS 还需 `child is root!`/`exploit complete`/`KernelSU ready`；日志按设备 `Download/lsprivilege-debug-log/<时间>/` 与本地 `boot-work/run<N>-btf-layout.log` 归档，panic 附 pstore。`KERNEL-PANIC-01`：单次 panic 不归因。

## 明确保留

不动批次 1/2 代码、`kernelsnitch/`、`LegacyProfileConverter.kt`、PRIV1 v2 与双侧字段表、`RouteKind`/`kRouteCatalog`、frontend/backend、`PayloadPage` 与 `put32/put64`、session 单例与 `g_direct_map_end`、非 compact word 表、NFDS=320、所有其它偏移、v1 转换路径。

## 进度

- [x] 用户批准（2026-11-29）
- [x] 只读调研与计划
- [x] 实现 word 表、诊断、放置检查
- [x] 主机测试（13 项通过）、NDK 构建（零告警）、clang-tidy（零 findings）、`cmp_disasm`（PASS，带已复核位移）
- [x] 两次冷机运行（run24、run25）与门禁归档：`device-gates/select-stack-btf-layout.md`，判定 FAIL
- [ ] 据证据决定后续；不再有依据继续盲改
