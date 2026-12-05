package com.stealzalut.mobile.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.AppSettings
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlSlider
import com.stealzalut.mobile.ui.components.SzlTactileChip
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import kotlin.math.roundToInt

/**
 * Scalable Export Format, Quality, Resolution & Color Space BottomSheet for V9 Settings.
 * Reuses [SzlBottomSheetContainer] and [SzlTactileChip] to avoid duplicated UI boilerplate.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportOptionsBottomSheet(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val monoFont = LocalFontSpec.current.mono
    val formats = listOf("JPEG", "PNG")
    val resolutions = listOf(
        1920 to stringResource(R.string.studio_export_res_1080p),
        2560 to "1440p", // GUARD_ALLOW
        3840 to stringResource(R.string.studio_export_res_4k),
        0 to stringResource(R.string.settings_res_native)
    )
    val colorSpaces = listOf(
        "srgb" to stringResource(R.string.color_space_srgb),
        "display_p3" to stringResource(R.string.color_space_display_p3),
        "adobe_rgb" to stringResource(R.string.color_space_adobe_rgb),
        "rec709" to stringResource(R.string.color_space_rec709)
    )

    SzlBottomSheetContainer(
        title = stringResource(R.string.settings_sheet_export_title),
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)) {
            Text(
                text = stringResource(R.string.settings_row_export_format),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = monoFont,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                formats.forEach { fmt ->
                    SzlTactileChip(
                        label = fmt,
                        selected = settings.exportFormat.equals(fmt, ignoreCase = true),
                        onClick = { onUpdateSettings(settings.copy(exportFormat = fmt)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = settings.exportFormat.equals("JPEG", ignoreCase = true),
            enter = fadeIn(tween(AppConstants.ANIM_DURATION_STANDARD_MS)) +
                expandVertically(tween(AppConstants.ANIM_DURATION_STANDARD_MS)),
            exit = fadeOut(tween(AppConstants.ANIM_DURATION_FAST_MS)) +
                shrinkVertically(tween(AppConstants.ANIM_DURATION_FAST_MS))
        ) {
            SzlSlider(
                title = stringResource(R.string.settings_row_quality),
                value = (settings.exportQuality / 100f).coerceIn(0.70f, 1.0f),
                onValueChange = { fraction ->
                    val q = (fraction * 100f).roundToInt().coerceIn(70, 100)
                    onUpdateSettings(settings.copy(exportQuality = q))
                },
                min = 0.70f,
                max = 1.0f,
                step = 0.01f,
                defaultValue = 0.95f
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)) {
            Text(
                text = stringResource(R.string.settings_row_resolution),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = monoFont,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                resolutions.forEach { (dim, label) ->
                    SzlTactileChip(
                        label = label,
                        selected = settings.maxExportDim == dim,
                        onClick = { onUpdateSettings(settings.copy(maxExportDim = dim)) }
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)) {
            Text(
                text = stringResource(R.string.settings_row_color_space),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = monoFont,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                colorSpaces.forEach { (key, label) ->
                    SzlTactileChip(
                        label = label,
                        selected = settings.exportColorSpace.equals(key, ignoreCase = true),
                        onClick = { onUpdateSettings(settings.copy(exportColorSpace = key)) }
                    )
                }
            }
        }
    }
}

/**
 * Scalable Default Algorithm Selector BottomSheet.
 */
@Composable
fun AlgorithmBottomSheet(
    selectedMethod: ColorTransferMethod,
    onSelectMethod: (ColorTransferMethod) -> Unit,
    onDismiss: () -> Unit
) {
    SzlBottomSheetContainer(
        title = stringResource(R.string.settings_sheet_method_title),
        onDismiss = onDismiss,
        scrollable = true
    ) {
        ColorTransferMethod.entries.forEach { method ->
            SzlActionRow(
                title = stringResource(method.displayNameRes),
                selected = method == selectedMethod,
                onClick = {
                    onSelectMethod(method)
                    onDismiss()
                }
            )
        }
    }
}

/**
 * Scalable N-Language Selector BottomSheet.
 */
@Composable
fun LanguageBottomSheet(
    currentLanguageTag: String?,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val languages = listOf(
        "fr" to stringResource(R.string.settings_lang_fr),
        "en" to stringResource(R.string.settings_lang_en),
        "es" to stringResource(R.string.settings_lang_es)
    )
    val activeCode = currentLanguageTag ?: "fr"

    SzlBottomSheetContainer(
        title = stringResource(R.string.settings_sheet_language_title),
        onDismiss = onDismiss
    ) {
        languages.forEach { (code, label) ->
            SzlActionRow(
                title = label,
                selected = activeCode == code,
                onClick = {
                    onSelectLanguage(code)
                    onDismiss()
                }
            )
        }
    }
}
