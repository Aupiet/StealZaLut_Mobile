package com.stealzalut.mobile.data.model

import androidx.compose.runtime.Immutable

/**
 * Persisted palette configuration generated locally from a 3D LUT or preset.
 */
@Immutable
data class CustomLutThemeConfig(
    val name: String,
    val backgroundArgb: Long,
    val surfaceArgb: Long,
    val accentArgb: Long,
    val onBackgroundArgb: Long,
    val isDark: Boolean = true
)
