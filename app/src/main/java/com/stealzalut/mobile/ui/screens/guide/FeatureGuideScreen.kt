package com.stealzalut.mobile.ui.screens.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlScreenTopBar
import com.stealzalut.mobile.ui.components.SzlScrollHairlineDivider
import com.stealzalut.mobile.ui.components.SzlTactileChip
import com.stealzalut.mobile.ui.theme.RoundedSzlIconSet
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors

/**
 * Modular Feature Guide and Help Screen.
 * Provides interactive discovery and professional documentation for all tools.
 */
@Composable
fun FeatureGuideScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<FeatureCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val context = LocalContext.current
    val icons = MaterialTheme.icons

    // Intercept system Back when inside a tool detail sub-menu or active search
    BackHandler(enabled = selectedItemId == null && searchQuery.isNotEmpty()) {
        searchQuery = ""
    }
    BackHandler(enabled = selectedItemId != null) {
        selectedItemId = null
    }

    AnimatedContent(
        targetState = selectedItemId,
        transitionSpec = {
            fadeIn(tween(AppConstants.ANIM_DURATION_STANDARD_MS))
                .togetherWith(fadeOut(tween(AppConstants.ANIM_DURATION_FAST_MS)))
        },
        label = "FeatureGuideTransition",
        modifier = modifier
    ) { activeId ->
        if (activeId == null) {
            // --- 1. LIST VIEW ---
            val filteredItems = remember(selectedCategory, searchQuery) {
                FeatureGuideRegistry.filter(
                    category = selectedCategory,
                    query = searchQuery,
                    resolveString = { context.getString(it) }
                )
            }

            val listState = rememberLazyListState()
            val isScrolled by remember { derivedStateOf { listState.canScrollBackward } }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Top App Bar
                SzlScreenTopBar(
                    title = stringResource(R.string.guide_title),
                    trailingAction = {
                        SzlHeaderPillButton(
                            label = stringResource(R.string.guide_back),
                            leadingIcon = icons.actionBack,
                            onClick = onNavigateBack
                        )
                    },
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingSpacious,
                        vertical = AppDimens.SpacingMedium
                    )
                )

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.guide_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = icons.actionSearch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall)
                )

                // Category Chips Carousel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    SzlTactileChip(
                        label = stringResource(R.string.guide_cat_all),
                        selected = selectedCategory == null,
                        unselectedContainerColor = MaterialTheme.colorScheme.surface,
                        onClick = { selectedCategory = null }
                    )

                    FeatureCategory.entries.forEach { cat ->
                        SzlTactileChip(
                            label = stringResource(cat.labelRes),
                            selected = selectedCategory == cat,
                            unselectedContainerColor = MaterialTheme.colorScheme.surface,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                        )
                    }
                }

                SzlScrollHairlineDivider(visible = isScrolled)
                Spacer(modifier = Modifier.height(AppDimens.SpacingSmall))

                // Tools List
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = AppDimens.SpacingSpacious),
                    contentPadding = PaddingValues(bottom = AppDimens.SpacingMassive),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        SzlActionRow(
                            title = stringResource(item.titleRes),
                            subtitle = stringResource(item.shortDescRes),
                            valueBadge = stringResource(item.category.labelRes),
                            leadingIcon = item.iconProvider(RoundedSzlIconSet),
                            showChevron = true,
                            containerColor = MaterialTheme.colorScheme.surface,
                            onClick = { selectedItemId = item.id }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(AppDimens.SpacingLarge))
                    }
                }
            }
        } else {
            // --- 2. DETAIL VIEW ---
            val item = FeatureGuideRegistry.getById(activeId)
            if (item != null) {
                FeatureGuideDetailView(
                    item = item,
                    onBack = { selectedItemId = null }
                )
            }
        }
    }
}

@Composable
private fun FeatureGuideDetailView(
    item: FeatureGuideItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icons = MaterialTheme.icons
    val detailScrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { detailScrollState.canScrollBackward } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Detail Header Bar
        SzlScreenTopBar(
            title = stringResource(item.titleRes),
            showBottomDivider = isScrolled,
            trailingAction = {
                SzlHeaderPillButton(
                    label = stringResource(R.string.guide_back),
                    leadingIcon = icons.actionBack,
                    onClick = onBack
                )
            },
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingSpacious,
                vertical = AppDimens.SpacingMedium
            )
        )

        // Scrollable Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(detailScrollState)
                .padding(horizontal = AppDimens.SpacingSpacious)
        ) {
            // Reference Photo Showcase (for Style Transfer & 3D LUT Generation)
            if (item.demoType in listOf(
                    FeatureDemoType.STYLE_TRANSFER,
                    FeatureDemoType.LUT_ALGORITHMS,
                    FeatureDemoType.LUT_PROTECTIONS,
                    FeatureDemoType.LUT_LATTICE
                )
            ) {
                Text(
                    text = stringResource(R.string.guide_reference_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = AppDimens.SpacingSmall, bottom = AppDimens.SpacingSmall)
                )

                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
                    color = MaterialTheme.szlColors.photoDarkroom,
                    border = BorderStroke(
                        AppDimens.BorderThin,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusLarge))
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(AppDimens.FeatureDemoReferenceHeight)
                                .clip(RoundedCornerShape(topStart = AppDimens.CornerRadiusLarge, topEnd = AppDimens.CornerRadiusLarge))
                        ) {
                            Image(
                                painter = painterResource(R.drawable.guide_sample_reference),
                                contentDescription = stringResource(R.string.guide_sample_reference_label),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(AppDimens.SpacingSmall)
                            ) {
                                Text(
                                    text = stringResource(R.string.guide_sample_reference_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.guide_reference_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(AppDimens.SpacingMedium)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppDimens.SpacingLarge))
            }

            // Interactive Demo Card
            Text(
                text = stringResource(R.string.guide_section_interactive_demo),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = AppDimens.SpacingSmall, bottom = AppDimens.SpacingSmall)
            )
            InteractiveBeforeAfterSlider(toolId = item.id)

            Spacer(modifier = Modifier.height(AppDimens.SpacingLarge))

            // Explanation & Best Practices
            Text(
                text = stringResource(R.string.guide_section_explanation),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = AppDimens.SpacingSmall)
            )
            SzlBlockCard(
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE),
                contentPadding = AppDimens.SpacingMedium,
                contentSpacing = AppDimens.SpacingExtraSmall
            ) {
                Text(
                    text = stringResource(item.detailedExplanationRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(AppDimens.SpacingLarge))

            // Key Parameters
            Text(
                text = stringResource(R.string.guide_section_parameters),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = AppDimens.SpacingSmall)
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                item.keyParameters.forEach { param ->
                    SzlBlockCard(
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE),
                        contentPadding = AppDimens.SpacingMedium,
                        contentSpacing = AppDimens.SpacingMicro
                    ) {
                        Text(
                            text = stringResource(param.nameRes),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(param.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppDimens.SpacingHuge))
        }
    }
}
