package com.stealzalut.mobile.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.UiText
import com.stealzalut.mobile.data.model.AppSettings
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlBlockHeader
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlScreenTopBar
import com.stealzalut.mobile.ui.components.SzlTactileChip
import com.stealzalut.mobile.ui.components.SzlThemePreviewCard
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.screens.settings.AlgorithmBottomSheet
import com.stealzalut.mobile.ui.screens.settings.ExportOptionsBottomSheet
import com.stealzalut.mobile.ui.screens.settings.LanguageBottomSheet
import com.stealzalut.mobile.ui.screens.settings.LutThemeBottomSheet
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.LutThemeGenerator
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel

private const val STORAGE_QUOTA_MB = 25

/**
 * Modular & Scalable V9 Settings Screen (Figma 25 & 26):
 * - Direct vertical stack of independent reusable [SzlBlockCard] blocks (no nested sub-pages).
 * - Bloc 1: HorizontalPager Theme UI carousel (inline Apply CTA inside card) + "+ Depuis LUT".
 * - Bloc 2: Export & 3D LUT (17³/33³/65³ direct chips + scalable Format & Algorithm BottomSheets).
 * - Bloc 3: Language selector card (opens scalable BottomSheet).
 * - Bloc 4: Storage & 7-day Cache gauge + direct cleanup controls.
 * - Bloc 5: Maintenance & Diagnostic entry opening [MaintenanceMonitorScreen].
 */
@Composable
fun SettingsScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentPhotos by viewModel.recentPhotos.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showMaintenanceScreen by remember { mutableStateOf(false) }
    var showLutThemeSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showAlgorithmSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
        if (uiState.savedPresets.isEmpty()) viewModel.loadSavedPresets()
    }

    if (showMaintenanceScreen) {
        BackHandler { showMaintenanceScreen = false }
        MaintenanceMonitorScreen(
            viewModel = viewModel,
            onDismiss = { showMaintenanceScreen = false }
        )
        return
    }

    if (showLutThemeSheet) {
        LutThemeBottomSheet(
            savedPresets = uiState.savedPresets,
            onImportCubeUri = viewModel::importCubeAsPresetFromUri,
            onApplyTheme = { config -> viewModel.applyCustomLutTheme(config) },
            onDismiss = { showLutThemeSheet = false }
        )
    }

    if (showExportSheet) {
        ExportOptionsBottomSheet(
            settings = uiState.settings,
            onUpdateSettings = viewModel::updateSettings,
            onDismiss = { showExportSheet = false }
        )
    }

    if (showAlgorithmSheet) {
        AlgorithmBottomSheet(
            selectedMethod = uiState.settings.defaultMethod,
            onSelectMethod = { method ->
                viewModel.updateSettings(uiState.settings.copy(defaultMethod = method))
            },
            onDismiss = { showAlgorithmSheet = false }
        )
    }

    if (showLanguageSheet) {
        LanguageBottomSheet(
            currentLanguageTag = uiState.currentLanguageTag,
            onSelectLanguage = viewModel::setLanguage,
            onDismiss = { showLanguageSheet = false }
        )
    }

    SettingsScreenContent(
        settings = uiState.settings,
        storageUsedMb = (uiState.recentCacheSizeMb + uiState.cacheSizeMb).toFloat(),
        currentLanguageTag = uiState.currentLanguageTag,
        versionName = BuildConfig.VERSION_NAME,
        canClearRecents = uiState.recentCacheSizeMb > 0.001 || recentPhotos.isNotEmpty(),
        canClearCache = uiState.cacheSizeMb > 0.001,
        onSelectTheme = { themeId ->
            viewModel.updateSettings(uiState.settings.copy(selectedThemeId = themeId))
            val themeName = if (themeId == AppThemes.THEME_CUSTOM_LUT) {
                uiState.settings.customLutTheme?.name ?: context.getString(R.string.theme_custom_lut)
            } else {
                AppThemes.allThemes.firstOrNull { it.id == themeId }?.let { context.getString(it.nameRes) } ?: themeId
            }
            viewModel.showFeedbackMessage(UiText.from(R.string.msg_theme_applied, themeName))
        },
        onSelectLutSize = { lutSize ->
            viewModel.updateSettings(uiState.settings.copy(defaultLutSize = lutSize))
        },
        onOpenLutThemeSheet = { showLutThemeSheet = true },
        onOpenExportSheet = { showExportSheet = true },
        onOpenAlgorithmSheet = { showAlgorithmSheet = true },
        onOpenLanguageSheet = { showLanguageSheet = true },
        onClearRecentPhotos = viewModel::clearRecentPhotos,
        onClearCache = viewModel::clearCache,
        onNavigateToGuide = { viewModel.navigateTo(AppDestination.GUIDE) },
        onOpenMaintenance = { showMaintenanceScreen = true },
        modifier = modifier
    )
}

@Composable
fun SettingsScreenContent(
    settings: AppSettings,
    storageUsedMb: Float,
    currentLanguageTag: String?,
    versionName: String,
    onSelectTheme: (String) -> Unit,
    onSelectLutSize: (LutSize) -> Unit,
    onOpenLutThemeSheet: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onOpenAlgorithmSheet: () -> Unit,
    onOpenLanguageSheet: () -> Unit,
    onClearRecentPhotos: () -> Unit,
    onClearCache: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onOpenMaintenance: () -> Unit,
    canClearRecents: Boolean = storageUsedMb > 0f,
    canClearCache: Boolean = storageUsedMb > 0f,
    modifier: Modifier = Modifier
) {
    val monoFont = LocalFontSpec.current.mono
    val haptic = LocalHapticFeedback.current

    val themes = remember(settings.customLutTheme) {
        val customSpec = settings.customLutTheme?.let { LutThemeGenerator.toThemeSpec(it) }
        if (customSpec != null) AppThemes.allThemes + customSpec else AppThemes.allThemes
    }
    val initialThemeIndex = remember(settings.selectedThemeId, themes.size) {
        themes.indexOfFirst { it.id == settings.selectedThemeId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialThemeIndex,
        pageCount = { themes.size }
    )

    LaunchedEffect(settings.selectedThemeId, themes.size) {
        val targetIndex = themes.indexOfFirst { it.id == settings.selectedThemeId }
        if (targetIndex in themes.indices && targetIndex != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    val formatSummary = if (settings.exportFormat.equals("JPEG", ignoreCase = true)) {
        "${settings.exportFormat} • ${settings.exportQuality}%"
    } else {
        settings.exportFormat
    }
    val languageLabel = when (currentLanguageTag?.lowercase()) {
        "en" -> stringResource(R.string.settings_lang_en)
        "es" -> stringResource(R.string.settings_lang_es)
        else -> stringResource(R.string.settings_lang_fr)
    }
    val versionLabel = "v$versionName"

    val listState = rememberLazyListState()
    val isScrolled by remember { derivedStateOf { listState.canScrollBackward } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // --- Pinned Top Header: Réglages + Guide pill ---
        SzlScreenTopBar(
            title = stringResource(R.string.nav_settings),
            showBottomDivider = isScrolled,
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingSpacious,
                vertical = AppDimens.SpacingMedium
            ),
            trailingAction = {
                SzlHeaderPillButton(
                    label = stringResource(R.string.settings_btn_guide),
                    onClick = onNavigateToGuide,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    borderColor = MaterialTheme.colorScheme.outlineVariant
                )
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = AppDimens.SpacingSpacious,
                end = AppDimens.SpacingSpacious,
                top = AppDimens.SpacingMedium,
                bottom = AppDimens.SpacingMassive
            ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingStandard)
        ) {
            // --- Bloc 1: Thème UI Carousel + "+ Depuis LUT" ---
            item(key = "settings_bloc_theme") {
                SzlBlockCard {
                    SzlBlockHeader(
                        title = stringResource(
                            R.string.settings_block_theme_counter,
                            pagerState.currentPage + 1,
                            themes.size
                        ),
                        trailing = {
                            SzlHeaderPillButton(
                                label = stringResource(R.string.settings_btn_from_lut),
                                onClick = onOpenLutThemeSheet,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                borderColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    )

                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = AppDimens.CarouselHorizontalPeek),
                        pageSpacing = AppDimens.SpacingNormal,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val spec = themes[page]
                        val specName = spec.customName ?: stringResource(spec.nameRes)
                        val isActive = settings.selectedThemeId == spec.id
                        SzlThemePreviewCard(
                            title = specName,
                            badgeLabel = if (isActive) {
                                stringResource(R.string.settings_theme_badge_active)
                            } else {
                                stringResource(R.string.settings_theme_badge_preview)
                            },
                            scheme = spec.colorScheme,
                            isActive = isActive,
                            applyButtonLabel = if (isActive) {
                                stringResource(R.string.settings_theme_badge_active)
                            } else {
                                stringResource(R.string.settings_btn_apply_theme, specName)
                            },
                            onApplyClick = { onSelectTheme(spec.id) }
                        )
                    }

                    // Capsule pager indicators (matches Figma V9)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            AppDimens.SpacingSmall,
                            Alignment.CenterHorizontally
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        themes.forEachIndexed { idx, _ ->
                            val isCurrent = idx == pagerState.currentPage
                            val dotWidth by animateDpAsState(
                                targetValue = if (isCurrent) AppDimens.CarouselDotActiveWidth else AppDimens.DotIndicatorSize,
                                animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
                                label = "themeDotWidth"
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
                                label = "themeDotColor"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(AppDimens.DotIndicatorSize)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }

            // --- Bloc 2: Export & 3D LUT (17³ / 33³ / 65³ + Scalable Sheets) ---
            item(key = "settings_bloc_export") {
                SzlBlockCard {
                    SzlBlockHeader(title = stringResource(R.string.settings_block_export_lut))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                    ) {
                        LutSize.entries.forEach { lutSize ->
                            val displayDim = if (lutSize == LutSize.HIGH) 65 else lutSize.size
                            SzlTactileChip(
                                label = stringResource(R.string.preset_tag_lut_size, displayDim),
                                selected = settings.defaultLutSize == lutSize,
                                onClick = { onSelectLutSize(lutSize) },
                                useMonoFont = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SzlActionRow(
                        title = stringResource(R.string.settings_row_export_format),
                        valueBadge = formatSummary,
                        valueBadgeHighlighted = true,
                        showChevron = true,
                        onClick = onOpenExportSheet
                    )

                    SzlActionRow(
                        title = stringResource(R.string.settings_row_algorithm),
                        valueBadge = stringResource(settings.defaultMethod.displayNameRes),
                        showChevron = true,
                        onClick = onOpenAlgorithmSheet
                    )
                }
            }

            // --- Bloc 3: Language selector standalone block ---
            item(key = "settings_bloc_language") {
                SzlActionRow(
                    title = stringResource(R.string.settings_row_language),
                    valueBadge = languageLabel,
                    showChevron = true,
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = onOpenLanguageSheet
                )
            }

            // --- Bloc 4: Storage & Cache (7j) ---
            item(key = "settings_bloc_storage") {
                SzlBlockCard {
                    SzlBlockHeader(
                        title = stringResource(R.string.settings_block_storage_7d),
                        trailing = {
                            Text(
                                text = stringResource(
                                    R.string.settings_storage_ratio_mb,
                                    storageUsedMb,
                                    STORAGE_QUOTA_MB
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = monoFont,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    )

                    val animatedStorageProgress by animateFloatAsState(
                        targetValue = (storageUsedMb / STORAGE_QUOTA_MB.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_MEDIUM_MS),
                        label = "storageProgress"
                    )
                    LinearProgressIndicator(
                        progress = { animatedStorageProgress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = AppDimens.SpacingNone,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AppDimens.StorageGaugeHeight)
                            .clip(CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClearRecentPhotos()
                            },
                            enabled = canClearRecents,
                            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                            border = BorderStroke(
                                AppDimens.BorderThin,
                                if (canClearRecents) {
                                    MaterialTheme.colorScheme.outlineVariant
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = AppConstants.OPACITY_DISABLED_LABEL
                                )
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_btn_clear_recents),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClearCache()
                            },
                            enabled = canClearCache,
                            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                            border = BorderStroke(
                                AppDimens.BorderThin,
                                if (canClearCache) {
                                    MaterialTheme.colorScheme.outlineVariant
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                                }
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                    alpha = AppConstants.OPACITY_DISABLED_LABEL
                                )
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_btn_clear_cache_short),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // --- Bloc 5: Mandatory Maintenance & Diagnostic ---
            item(key = "settings_bloc_maintenance") {
                SzlBlockCard {
                    SzlBlockHeader(
                        title = stringResource(R.string.settings_block_maintenance),
                        trailing = {
                            Text(
                                text = versionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = monoFont,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SzlActionRow(
                        title = stringResource(R.string.settings_row_maintenance_monitor),
                        subtitle = stringResource(R.string.settings_row_crash_diagnostics),
                        leadingIcon = MaterialTheme.icons.statusSpeed,
                        showChevron = true,
                        onClick = onOpenMaintenance
                    )
                }
            }
        }
    }
}
