package com.stealzalut.mobile.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhotosStore
import com.stealzalut.mobile.data.model.AppSettings
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.screens.guide.FeatureGuideRegistry
import com.stealzalut.mobile.ui.screens.settings.SettingsAppearanceSubScreen
import com.stealzalut.mobile.ui.screens.settings.SettingsEngineSubScreen
import com.stealzalut.mobile.ui.screens.settings.SettingsExportSubScreen
import com.stealzalut.mobile.ui.screens.settings.SettingsStorageSubScreen
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.ThemeSpec
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel

enum class SettingsSubPage {
    MAIN,
    APPEARANCE,
    EXPORT,
    ENGINE,
    STORAGE
}

/**
 * Modernized Settings & Preferences Hub (Figma V7 `26:263`):
 * - Interactive 4-theme carousel directly on main screen (`Ambre`, `Cyan`, `OLED`, `Jour`).
 * - Concise `ENGINE & EXPORT` summary card opening dedicated sub-screens.
 * - `STORAGE & RECENTS` gauge (`X / 25 MB`), 7-day TTL display, and direct `Clear recents` / `Clear cache`.
 * - Clean `Application` card (`Language`, `Tools guide`, `License`).
 */
@Composable
fun SettingsScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val settings = uiState.settings
    var currentSubPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
    var showMaintenanceScreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    BackHandler(enabled = currentSubPage != SettingsSubPage.MAIN) {
        currentSubPage = SettingsSubPage.MAIN
    }

    AnimatedContent(
        targetState = currentSubPage,
        transitionSpec = { fadeIn().togetherWith(fadeOut()) },
        label = "SettingsSubPageTransition"
    ) { subPage ->
        when (subPage) {
            SettingsSubPage.MAIN -> {
                SettingsHubContent(
                    settings = settings,
                    recentCacheSizeMb = uiState.recentCacheSizeMb + uiState.cacheSizeMb,
                    currentLanguageTag = uiState.currentLanguageTag,
                    guideCount = FeatureGuideRegistry.items.size,
                    versionName = BuildConfig.VERSION_NAME,
                    onSelectTheme = { themeId ->
                        viewModel.updateSettings(settings.copy(selectedThemeId = themeId))
                    },
                    onNavigateToSubPage = { currentSubPage = it },
                    onNavigateToGuide = { viewModel.navigateTo(AppDestination.GUIDE) },
                    onClearRecentPhotos = { viewModel.clearRecentPhotos() },
                    onClearCache = { viewModel.clearCache() },
                    modifier = modifier
                )
            }
            SettingsSubPage.APPEARANCE -> {
                SettingsAppearanceSubScreen(
                    settings = settings,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onNavigateBack = { currentSubPage = SettingsSubPage.MAIN },
                    modifier = modifier
                )
            }
            SettingsSubPage.EXPORT -> {
                SettingsExportSubScreen(
                    settings = settings,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onNavigateBack = { currentSubPage = SettingsSubPage.MAIN },
                    modifier = modifier
                )
            }
            SettingsSubPage.ENGINE -> {
                SettingsEngineSubScreen(
                    settings = settings,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onNavigateBack = { currentSubPage = SettingsSubPage.MAIN },
                    modifier = modifier
                )
            }
            SettingsSubPage.STORAGE -> {
                SettingsStorageSubScreen(
                    settings = settings,
                    currentLanguageTag = uiState.currentLanguageTag,
                    cacheSizeMb = uiState.cacheSizeMb,
                    onSetLanguage = { viewModel.setLanguage(it) },
                    onClearCache = { viewModel.clearCache() },
                    onOpenMaintenance = { showMaintenanceScreen = true },
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onNavigateBack = { currentSubPage = SettingsSubPage.MAIN },
                    modifier = modifier
                )
            }
        }
    }

    if (showMaintenanceScreen) {
        MaintenanceMonitorScreen(
            viewModel = viewModel,
            onDismiss = { showMaintenanceScreen = false }
        )
    }
}

@Composable
fun SettingsHubContent(
    settings: AppSettings,
    recentCacheSizeMb: Double,
    currentLanguageTag: String?,
    guideCount: Int,
    versionName: String,
    onSelectTheme: (String) -> Unit,
    onNavigateToSubPage: (SettingsSubPage) -> Unit,
    onNavigateToGuide: () -> Unit,
    onClearRecentPhotos: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val titleFont = LocalFontSpec.current.title
    val monoFont = LocalFontSpec.current.mono

    val themeQuickCards = listOf(
        Triple(AppThemes.DEFAULT_THEME_ID, AppThemes.AmberNoir, stringResource(R.string.settings_theme_short_amber)),
        Triple(AppThemes.THEME_CYAN_STUDIO, AppThemes.CyanStudio, stringResource(R.string.settings_theme_short_cyan)),
        Triple(AppThemes.THEME_OLED_BLACK, AppThemes.OledBlack, stringResource(R.string.settings_theme_short_oled)),
        Triple(AppThemes.THEME_DAYLIGHT, AppThemes.Daylight, stringResource(R.string.settings_theme_short_day))
    )

    val colorSpaceLabel = when (settings.exportColorSpace.lowercase()) {
        "display_p3" -> stringResource(R.string.color_space_display_p3)
        "adobe_rgb" -> stringResource(R.string.color_space_adobe_rgb)
        "rec709" -> stringResource(R.string.color_space_rec709)
        else -> stringResource(R.string.color_space_srgb)
    }

    val currentLangLabel = when (currentLanguageTag ?: "fr") {
        "en" -> stringResource(R.string.settings_lang_en)
        "es" -> stringResource(R.string.settings_lang_es)
        else -> stringResource(R.string.settings_lang_fr)
    }

    val capMb = RecentSourcePhotosStore.DEFAULT_MAX_DISK_MB
    val progressFraction = (recentCacheSizeMb / capMb.toDouble()).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingMedium),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingStandard)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = titleFont,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "v$versionName",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = monoFont,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // --- Direct 4-Theme Carousel ---
        Text(
            text = stringResource(R.string.settings_section_appearance),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
        ) {
            themeQuickCards.forEach { (themeId, spec, shortLabel) ->
                val isSelected = settings.selectedThemeId == themeId
                ThemeQuickChip(
                    spec = spec,
                    label = shortLabel,
                    selected = isSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTheme(themeId)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // --- Engine & Export Card ---
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingLarge),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
            ) {
                Text(
                    text = stringResource(R.string.settings_section_engine_export),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = monoFont,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_default_algo),
                    value = stringResource(settings.defaultMethod.displayNameRes),
                    monoFont = monoFont,
                    onClick = { onNavigateToSubPage(SettingsSubPage.ENGINE) }
                )
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_lut_grid),
                    value = "${settings.defaultLutSize.size}³",
                    monoFont = monoFont,
                    onClick = { onNavigateToSubPage(SettingsSubPage.ENGINE) }
                )
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_color_space),
                    value = colorSpaceLabel,
                    monoFont = monoFont,
                    onClick = { onNavigateToSubPage(SettingsSubPage.EXPORT) }
                )
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_image_format),
                    value = "${settings.exportFormat} ${settings.exportQuality}%",
                    monoFont = monoFont,
                    onClick = { onNavigateToSubPage(SettingsSubPage.EXPORT) }
                )
            }
        }

        // --- Storage & Recents Card ---
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingLarge),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_section_storage_recents),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.szlColors.slotAAccent
                    )
                    Text(
                        text = stringResource(R.string.settings_storage_ratio_mb, recentCacheSizeMb, capMb),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimens.StorageGaugeHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.szlColors.sliderInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.szlColors.slotAAccent)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_row_recent_ttl),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_recent_ttl_value),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                ) {
                    StorageActionPill(
                        label = stringResource(R.string.settings_btn_clear_recents),
                        onClick = onClearRecentPhotos,
                        modifier = Modifier.weight(1f)
                    )
                    StorageActionPill(
                        label = stringResource(R.string.settings_btn_clear_cache_short),
                        onClick = onClearCache,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // --- Application Card ---
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingLarge),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
            ) {
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_language),
                    value = currentLangLabel,
                    monoFont = monoFont,
                    valueBold = false,
                    onClick = { onNavigateToSubPage(SettingsSubPage.STORAGE) }
                )
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_tools_guide),
                    value = stringResource(R.string.settings_guide_cards_count, guideCount),
                    monoFont = monoFont,
                    valueBold = false,
                    onClick = onNavigateToGuide
                )
                SettingsKeyValueRow(
                    label = stringResource(R.string.settings_row_license),
                    value = stringResource(R.string.settings_license_mit),
                    monoFont = monoFont,
                    valueBold = false,
                    onClick = { onNavigateToSubPage(SettingsSubPage.STORAGE) }
                )
            }
        }

        Spacer(modifier = Modifier.height(AppDimens.ListBottomPadding))
    }
}

@Composable
private fun ThemeQuickChip(
    spec: ThemeSpec,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(AppDimens.ThemeCardCornerRadius),
        color = spec.colorScheme.background,
        border = BorderStroke(
            width = if (selected) AppDimens.BorderThick else AppDimens.BorderThin,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingNormal, vertical = AppDimens.SpacingNormal),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            Box(
                modifier = Modifier
                    .size(AppDimens.ThemeSwatchDotSize)
                    .clip(CircleShape)
                    .background(spec.colorScheme.primary)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = spec.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsKeyValueRow(
    label: String,
    value: String,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    valueBold: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = AppDimens.SpacingMicro),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = monoFont,
            fontWeight = if (valueBold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun StorageActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.defaultMinSize(minHeight = AppDimens.ButtonHeightCompact)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingSmall),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
