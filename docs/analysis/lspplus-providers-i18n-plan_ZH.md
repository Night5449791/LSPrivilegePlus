# LSPrivilege+ 多 Root Provider 与多语言计划（2026-11-29）

[English](lspplus-providers-i18n-plan.md)

## 当前状态与基线

分支 `very-not-stable-dev`，工作树 commit `d1dbb2dd`。`poc-hub` 模块（application id `com.Night5449791.LSPrivilegePlus`）当前只识别 5 个 KernelSU 系包名、只解析 `libksud.so`，资源只有 en/zh 且没有应用内语言切换。`CVE-2026-98260` 的 fake 模式向预编译 `timer-z10x` 写入 `su_manager_pkg` 与 `ksud_path`，其内嵌脚本只支持 `ksud late-load`。

## 目标与约束

- 检测并允许用户选择 KernelSU、KernelSU Next（`com.rifsxd.ksunext`）、APatch、Magisk 管理器，选择结果持久化。
- 解析每个 provider 的 daemon 路径并为 native handoff 写入 provider 元数据；保持原有 `ksud_path` 契约字节兼容，`timer-z10x` 行为不变。
- 增加应用内语言选择（跟随系统 / English / 简体中文），仅打包 en/zh 两种语言。
- 非目标：不改 native 源码、不新增 CVE PoC、不改 `LSPRIVILEGE_KSUD` 语义、不宣称 APatch/Magisk 的 fake 模式可用——当前预编译二进制无法完成 `ksud late-load`，UI 会明确标注不支持。
- 等级：M。跨层文件名与 handoff 格式不变，只改 Kotlin 侧探测、选择、暂存元数据与 UI。

## 改动清单

| 文件 | 改动 | 原因 |
|---|---|---|
| `poc-hub/.../shell/RootProvider.kt`（新增） | provider 注册表：包名、daemon 库、兜底路径、`supportsKsudLateLoad` | provider 事实单一权威 |
| `poc-hub/.../shell/ShizukuState.kt` | `KsuProbe` 改为 `RootProbe` + 候选列表 | 承载 provider 与 daemon 路径 |
| `poc-hub/.../shell/ShellRunner.kt` | 用 `pm list -3` 探测、按 provider 解析 daemon、新增暂存辅助函数 | 多 provider 探测 |
| `poc-hub/.../ui/PocHubViewModel.kt` | 选择持久化、按 provider 暂存、对不支持者给出警告 | 消费新探测数据 |
| `poc-hub/.../ui/PocHubApp.kt` | Root 管理器选择器与语言选择器对话框、警告文案 | 用户可见支持 |
| `poc-hub/.../MainActivity.kt` | `attachBaseContext` 应用 locale，切换后 recreate | 应用内语言切换 |
| `poc-hub/src/main/res/values{,-zh}/strings.xml` | 新增 provider/语言字符串 | 本地化 |
| `poc-hub/build.gradle.kts` | `localeFilters = ["en","zh"]` | 只保留请求的语言 |
| `poc-hub/.../data/PocCatalog.kt` | 修正 64560 资产名为 `.bin` 结尾 | 原资产无法打开 |

## 数据流差异

之前：`probe()` → 第一个 KSU 包 + 固定 `libksud.so` 候选 → 写入两个暂存文件。

之后：`probe(selected)` → 已安装包与 daemon 兜底路径生成候选列表 → UI 选择并持久化 → 写入原两个文件，额外写 `root_provider` 与 `root_daemon`（增量）。native 只读原两个文件，攻击路径不变。

不变量：`/data/local/tmp/su_manager_pkg` 与 `/data/local/tmp/ksud_path` 内容保持单行、去首尾空白。

## 兼容与回滚

默认自动选择第一个候选；清除 SharedPreferences 即恢复仅 KSU 设备的原行为。不替换 native 二进制或 profile；回滚只需还原上述 Kotlin/资源文件。

## 验证矩阵

| 批次 | 命令/动作 | 预期 |
|---|---|---|
| 编译 | Codespace 中 `./gradlew :poc-hub:assembleDebug`（JDK 21、SDK 37） | BUILD SUCCESSFUL |
| 静态 | `aapt dump badging` | 包名 `com.Night5449791.LSPrivilegePlus`、标签 `LSPrivilege+`、仅 en/zh |
| 真机 | 安装后打开语言对话框 | 中英切换后所有文案立即变化 |
| 真机 | 打开管理器选择器 | 列出检测到的 provider；选择后 `onResume` 仍保持 |
| 真机 | CVE-2026-98260 的 `build probe` | 产生日志，无 provider 相关异常 |
| 未执行 | APatch/Magisk 的 fake 模式 | 明确不支持，不宣称成功 |

## 明确保留

native 源码、预编译资产、profile 格式、CVE 目录顺序、LSPrivilege 风格 UI 几何均不变；不重写现有 `ksud late-load` handoff。

## 进度

- [x] 计划已写
- [x] 实现 provider 注册表与探测
- [x] 实现选择、暂存与警告
- [x] 实现语言选择器与资源
- [x] 编译、传输、安装、验证（编译 + aapt + 真机启动；未宣称非 ksud provider 的 fake 模式可用）
