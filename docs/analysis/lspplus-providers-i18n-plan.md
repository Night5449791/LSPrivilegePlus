# LSPrivilege+ multi-provider and i18n plan (2026-11-29)

[简体中文](lspplus-providers-i18n-plan_ZH.md)

## Current state and baseline

Branch `very-not-stable-dev`, working tree commit `d1dbb2dd`. The `poc-hub` module (application id `com.Night5449791.LSPrivilegePlus`) detects only five KernelSU-family packages, resolves only `libksud.so`, and offers en/zh resources with no in-app language choice. `CVE-2026-98260` fake mode stages `su_manager_pkg` and `ksud_path` for the prebuilt `timer-z10x` binary, whose embedded script only understands `ksud late-load`.

## Goals and constraints

- Detect and let the user select KernelSU, KernelSU Next (`com.rifsxd.ksunext`), APatch and Magisk managers, with persistent selection.
- Resolve each provider's daemon path and stage provider metadata for the native handoff; keep the existing `ksud_path` contract byte-compatible so `timer-z10x` behavior is unchanged.
- Add an in-app language selector (system / English / 简体中文) while keeping en/zh as the only bundled locales.
- Non-goals: no native source change, no new CVE PoC, no change to `LSPRIVILEGE_KSUD` semantics, no claim that APatch/Magisk fake mode works — those providers cannot complete `ksud late-load` with the current prebuilt binary and are marked as unsupported in the UI.
- Level: M. The cross-layer file names and handoff format stay unchanged; only Kotlin-side detection, selection, staged metadata and UI change.

## Change list

| File | Change | Reason |
|---|---|---|
| `poc-hub/.../shell/RootProvider.kt` (new) | Provider registry: packages, daemon libs, fallbacks, `supportsKsudLateLoad` | Single authority for provider facts |
| `poc-hub/.../shell/ShizukuState.kt` | Replace `KsuProbe` with `RootProbe` + candidate list | Carry provider and daemon path |
| `poc-hub/.../shell/ShellRunner.kt` | Probe via `pm list -3`, resolve daemon per provider, stage helpers | Multi-provider detection |
| `poc-hub/.../ui/PocHubViewModel.kt` | Selection persistence, provider-aware staging, warning for unsupported providers | Consume new probe data |
| `poc-hub/.../ui/PocHubApp.kt` | Root manager picker and language picker dialogs, warning labels | User-facing support |
| `poc-hub/.../MainActivity.kt` | Locale override via `attachBaseContext`, recreate on change | In-app language switch |
| `poc-hub/src/main/res/values{,-zh}/strings.xml` | Add provider/language strings | Localization |
| `poc-hub/build.gradle.kts` | `localeFilters = ["en","zh"]` | Keep only requested locales |
| `poc-hub/.../data/PocCatalog.kt` | Fix 64560 asset name to include `.bin` | Existing asset cannot be opened |

## Data-flow differences

Before: `ShellRunner.probe()` → first KSU package + fixed `libksud.so` candidates → `PocHubViewModel` writes two staged files.

After: `ShellRunner.probe(selected)` → candidate list from installed packages and daemon fallbacks → UI selection persisted in SharedPreferences → `PocHubViewModel` writes the original two files plus `root_provider` and `root_daemon` (additive). The native binary keeps reading only the original two files, so the attack path is unchanged.

Invariant: `/data/local/tmp/su_manager_pkg` and `/data/local/tmp/ksud_path` keep the same content shape (single line, trimmed).

## Compatibility and rollback

Selection defaults to auto (first detected candidate). Clearing `lspplus_prefs` restores the original behavior for KSU-only devices. No native binary or profile is replaced; rollback is a source revert of the listed Kotlin/resource files.

## Verification matrix

| Batch | Command / action | Expected |
|---|---|---|
| Compile | `./gradlew :poc-hub:assembleDebug` in Codespace (JDK 21, SDK 37) | BUILD SUCCESSFUL |
| Static | `aapt dump badging` | package `com.Night5449791.LSPrivilegePlus`, label `LSPrivilege+`, locales en/zh only |
| Device | install APK, open app, language dialog | switching en/zh changes all UI strings immediately |
| Device | manager picker | detected providers listed; selection persists after `onResume` |
| Device | `build probe` preset on CVE-2026-98260 | log lines produced, no new root provider change |
| Not run | fake mode with APatch/Magisk | explicitly unsupported; no claim of success |

## Explicit preservation

Native sources, prebuilt assets, profile format, CVE catalog order and the LSPrivilege-style UI geometry stay unchanged. The existing `ksud late-load` handoff is not rewritten.

## Progress

- [x] Design written
- [x] Implement provider registry and probe
- [x] Implement selection, staging and warnings
- [x] Implement language selector and resources
- [x] Build, transfer, install, verify (compile + aapt + on-device launch; fake mode with non-ksud providers not claimed)
