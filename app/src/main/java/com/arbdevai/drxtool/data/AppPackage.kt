package com.arbdevai.drxtool.data

data class AppPackage(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val apkSizeBytes: Long,
    val isUninstalledUser0: Boolean,
    val bloat: BloatInfo?
) {
    val isBloat: Boolean get() = bloat != null && bloat.risk != BloatRisk.DO_NOT_REMOVE
    val isProtected: Boolean get() = bloat?.risk == BloatRisk.DO_NOT_REMOVE
}
