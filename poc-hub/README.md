# PoC Hub

An Android module in `UniversalTempRoot` that lists multiple kernel CVE PoCs and runs
them as shell (uid 2000) through Shizuku. It does not modify the existing `app`
module.

> **Only for iQOO Z10x (`6.1.145-android14-11-gfa939bde48aa`).** The CVE-2026-98260
> POSIX CPU timer PoC is kernel-specific (timer structure layout, offsets, and timing
> are built for that exact kernel), so LSPrivilege+ does not work on other devices or
> kernels.

## Included PoCs

| CVE | Status | Notes |
|---|---|---|
| CVE-2026-98260 | Working on iQOO Z10x `6.1.145-android14-11-gfa939bde48aa` only | POSIX CPU timer UAF; kernel-specific timer layout/offsets/timing, so not portable to other devices or kernels. `default`/`verify` gives uid 0 shell; `fake` writes `su_manager_pkg` + `ksud_path`, clears vr.ko tags, and late-loads KernelSU. `ids` is a no-UAF diagnostic. |
| CVE-2026-43499 | Device/profile dependent | GhostLock futex-PI UAF via LSPrivilege native. Requires an exact `uname -r` PRIV1 profile. Two profiles are bundled. |

## Safety

- Every exploit run is marked DANGEROUS/HIGH. Wrong profiles can panic or reboot the device.
- `fake` and `verify` intentionally park and hold a fake cred page; a full reboot is the only clean cleanup.
- Run once per boot. Do not repeatedly tap a danger preset.
- Shizuku must be running and this package (`org.lsposed.pochub`) must be authorized in Shizuku Manager.

## Files

- `src/main/assets/native/timer-z10x`: CVE-2026-98260 PoC (arm64 static ELF).
- `src/main/assets/native/ghostlock`: CVE-2026-43499 PoC (arm64 PIE ELF).
- `src/main/assets/profiles/ghostlock/*.bin`: PRIV1 v2 profiles.
- `src/main/kotlin/.../data/PocCatalog.kt`: PoC list and presets.
- `src/main/kotlin/.../shell/ShellRunner.kt`: Shizuku process runner.

## Build

From the repository root:

```sh
./gradlew :poc-hub:assembleDebug
```

Requires JDK 21, Android SDK platform 37 preview (minor 2), and Gradle 9.7.1
(downloaded by the wrapper). No NDK/Rust is needed because native binaries are
shipped in assets.

The APK will be under `build/poc-hub/outputs/apk/debug/`.
