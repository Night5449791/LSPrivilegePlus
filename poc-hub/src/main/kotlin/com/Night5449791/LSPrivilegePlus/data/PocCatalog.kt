package com.Night5449791.LSPrivilegePlus.data

object PocCatalog {
    val all = listOf(
        PoC(
            id = "98260",
            cve = "CVE-2026-98260",
            title = "POSIX CPU timer UAF",
            summary = "timer helper UAF → uid 0 shell; fake mode late-loads KernelSU.",
            risk = Risk.DANGEROUS,
            binaryAsset = "native/timer-z10x",
            presets = listOf(
                PoC.Preset(
                    key = "exploit_root",
                    label = "Exploit + Root",
                    args = listOf("fake"),
                    writesManagerFiles = true,
                    danger = true,
                    timeoutMs = 180_000,
                ),
            ),
            finishMarker = "ROOT_SHELL_OK",
            note = "Fake mode intentionally parks; a full reboot is the only clean cleanup. Run once per boot.",
        ),
        PoC(
            id = "64560",
            cve = "CVE-2026-64560",
            title = "sysctl UAF write (fanout)",
            summary = "UHID fanout UAF → bootid write; device-specific port, not yet reliable on PD2445.",
            risk = Risk.HIGH,
            binaryAsset = "native/cve-2026-64560-fanout-iqooz10x.bin",
            presets = listOf(
                PoC.Preset(
                    key = "exploit_root",
                    label = "Exploit + Root",
                    writesManagerFiles = true,
                    danger = true,
                    timeoutMs = 180_000,
                ),
            ),
            note = "Six cold boots ended in BOOTID_WRITE_MISS on this device. Root startup is not verified.",
        ),
        PoC(
            id = "43499",
            cve = "CVE-2026-43499",
            title = "GhostLock futex-PI UAF",
            summary = "futex priority-inheritance UAF → W1 SELinux / W2 cred / ksud late-load.",
            risk = Risk.HIGH,
            binaryAsset = "native/ghostlock",
            needsKernelSu = true,
            profileAssets = listOf(
                "profiles/ghostlock/profile-vr.bin",
                "profiles/ghostlock/profile-select.bin",
            ),
            presets = listOf(
                PoC.Preset(
                    key = "exploit_root",
                    label = "Exploit + Root",
                    args = listOf(
                        "--load-prebuilt-profile",
                        "${ShellPaths.PROFILE_DIR}/profile-vr.bin",
                    ),
                    writesManagerFiles = true,
                    danger = true,
                    timeoutMs = 240_000,
                ),
            ),
            note = "GhostLock requires an exact uname -r profile; this build is device-specific.",
        ),
    )
}

object ShellPaths {
    const val WORK_DIR = "/data/local/tmp/poc-hub"
    const val BIN_DIR = "$WORK_DIR/bin"
    const val PROFILE_DIR = "$WORK_DIR/profiles"
}
