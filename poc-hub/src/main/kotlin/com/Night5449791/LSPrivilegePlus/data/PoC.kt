package com.Night5449791.LSPrivilegePlus.data

enum class Risk { LOW, MEDIUM, HIGH, DANGEROUS }

data class PoC(
    val id: String,
    val cve: String,
    val title: String,
    val summary: String,
    val risk: Risk,
    val binaryAsset: String,
    val presets: List<Preset>,
    val profileAssets: List<String> = emptyList(),
    val needsKernelSu: Boolean = false,
    val finishMarker: String? = null,
    val note: String = "",
) {
    data class Preset(
        val key: String,
        val label: String,
        val args: List<String> = emptyList(),
        val env: Map<String, String> = emptyMap(),
        val timeoutMs: Long = 120_000,
        val writesManagerFiles: Boolean = false,
        val danger: Boolean = false,
    )
}
