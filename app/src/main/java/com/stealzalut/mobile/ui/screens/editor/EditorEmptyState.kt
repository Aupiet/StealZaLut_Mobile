package com.stealzalut.mobile.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.EditorProject
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlBlockHeader
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlEmptyState
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlMediaCard
import com.stealzalut.mobile.ui.components.SzlRecentPhotosStrip
import com.stealzalut.mobile.ui.components.SzlScreenTopBar
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.icons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V10 Editor Landing & Projects Hub (Figma Screen 27).
 * - SzlScreenTopBar (`Éditeur` + `+ RAW / DNG`).
 * - Hero SzlBlockCard: full-width CTA (`Ouvrir une photo`) + `Récentes (cache 7j)` strip.
 * - 2-column `PROJETS EN COURS` grid using `SzlMediaCard` + `SzlBottomSheetContainer` actions.
 */
@Composable
fun EditorEmptyState(
    onSelectImage: () -> Unit,
    onSelectRawDng: (() -> Unit)? = null,
    recentPhotos: List<RecentSourcePhoto> = emptyList(),
    onOpenRecentPhoto: (RecentSourcePhoto) -> Unit = {},
    projects: List<EditorProject> = emptyList(),
    onOpenProject: (EditorProject) -> Unit = {},
    onRenameProject: (String, String) -> Unit = { _, _ -> },
    onDuplicateProject: (String) -> Unit = {},
    onDeleteProject: (String) -> Unit = {},
    previewRecentBitmaps: Map<String, Bitmap> = emptyMap(),
    previewProjectBitmaps: Map<String, Bitmap> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val monoFont = LocalFontSpec.current.mono
    var actionSheetProject by remember { mutableStateOf<EditorProject?>(null) }
    var projectToRename by remember { mutableStateOf<EditorProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var projectToDelete by remember { mutableStateOf<EditorProject?>(null) }

    actionSheetProject?.let { project ->
        SzlBottomSheetContainer(
            title = project.name,
            onDismiss = { actionSheetProject = null }
        ) {
            SzlActionRow(
                title = stringResource(R.string.project_action_rename),
                leadingIcon = MaterialTheme.icons.actionEdit,
                onClick = {
                    actionSheetProject = null
                    renameText = project.name
                    projectToRename = project
                }
            )
            SzlActionRow(
                title = stringResource(R.string.project_action_duplicate),
                leadingIcon = MaterialTheme.icons.actionDuplicate,
                onClick = {
                    actionSheetProject = null
                    onDuplicateProject(project.id)
                }
            )
            SzlActionRow(
                title = stringResource(R.string.project_action_delete),
                leadingIcon = MaterialTheme.icons.actionDelete,
                isDestructive = true,
                onClick = {
                    actionSheetProject = null
                    projectToDelete = project
                }
            )
        }
    }

    projectToRename?.let { proj ->
        SzlBottomSheetContainer(
            title = stringResource(R.string.project_rename_dialog_title),
            onDismiss = { projectToRename = null },
            showClosePill = true
        ) {
            OutlinedTextField(
                value = renameText,
                onValueChange = { renameText = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val trimmed = renameText.trim()
                    if (trimmed.isNotBlank()) {
                        onRenameProject(proj.id, trimmed)
                    }
                    projectToRename = null
                },
                enabled = renameText.isNotBlank(),
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.ButtonHeightStandard)
            ) {
                Text(
                    text = stringResource(R.string.project_action_rename),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    projectToDelete?.let { proj ->
        SzlBottomSheetContainer(
            title = stringResource(R.string.project_delete_confirm),
            onDismiss = { projectToDelete = null }
        ) {
            Text(
                text = proj.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SzlActionRow(
                title = stringResource(R.string.project_action_delete),
                leadingIcon = MaterialTheme.icons.actionDelete,
                isDestructive = true,
                onClick = {
                    onDeleteProject(proj.id)
                    projectToDelete = null
                }
            )
            SzlActionRow(
                title = stringResource(R.string.common_cancel),
                leadingIcon = MaterialTheme.icons.actionClose,
                onClick = { projectToDelete = null }
            )
        }
    }

    val gridState = rememberLazyGridState()
    val isScrolled by remember { derivedStateOf { gridState.canScrollBackward } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SzlScreenTopBar(
            title = stringResource(R.string.nav_editor),
            showBottomDivider = isScrolled,
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingSpacious,
                vertical = AppDimens.SpacingMedium
            ),
            trailingAction = onSelectRawDng?.let { onRaw ->
                {
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_pill_raw_dng),
                        onClick = onRaw
                    )
                }
            }
        )

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge),
            contentPadding = PaddingValues(
                start = AppDimens.SpacingSpacious,
                end = AppDimens.SpacingSpacious,
                top = AppDimens.SpacingMedium,
                bottom = AppDimens.SpacingMassive
            ),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            item(key = "editor_hero_card", span = { GridItemSpan(2) }) {
            SzlBlockCard {
                Button(
                    onClick = onSelectImage,
                    shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimens.ButtonHeightStandard)
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionAddPhoto,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.IconNormal)
                    )
                    Spacer(modifier = Modifier.width(AppDimens.SpacingMedium))
                    Text(
                        text = stringResource(R.string.editor_cta_open_photo),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedVisibility(
                    visible = recentPhotos.isNotEmpty(),
                    enter = fadeIn(tween(AppConstants.ANIM_DURATION_STANDARD_MS)) +
                        expandVertically(tween(AppConstants.ANIM_DURATION_STANDARD_MS)),
                    exit = fadeOut(tween(AppConstants.ANIM_DURATION_FAST_MS)) +
                        shrinkVertically(tween(AppConstants.ANIM_DURATION_FAST_MS))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)) {
                        SzlBlockHeader(title = stringResource(R.string.editor_recents_cache_7d))
                        SzlRecentPhotosStrip(
                            recentPhotos = recentPhotos,
                            onSelectPhoto = onOpenRecentPhoto,
                            previewBitmaps = previewRecentBitmaps
                        )
                    }
                }
            }
        }

        item(key = "editor_projects_header", span = { GridItemSpan(2) }) {
            SzlBlockHeader(
                title = stringResource(R.string.editor_projects_section_header),
                trailing = {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = projects.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = monoFont,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(
                                horizontal = AppDimens.SpacingMedium,
                                vertical = AppDimens.SpacingMicro
                            )
                        )
                    }
                }
            )
        }

        if (projects.isEmpty()) {
            item(key = "editor_projects_empty", span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppDimens.SpacingLarge),
                    contentAlignment = Alignment.Center
                ) {
                    SzlEmptyState(
                        icon = MaterialTheme.icons.navEditor,
                        title = stringResource(R.string.project_no_projects),
                        description = stringResource(R.string.editor_cta_open_photo)
                    )
                }
            }
        } else {
            items(projects, key = { "proj_${it.id}" }) { project ->
                val thumbPath = project.previewImagePath ?: project.sourceImagePath
                SzlMediaCard(
                    title = project.name,
                    subtitle = formatRelativeDate(project.updatedAt),
                    thumbnailPath = thumbPath,
                    previewBitmapOverride = previewProjectBitmaps[project.id],
                    thumbnailHeight = AppDimens.EditorProjectThumbHeight,
                    menuContentDescription = stringResource(R.string.editor_project_menu_desc),
                    onMenuClick = { actionSheetProject = project },
                    onClick = { onOpenProject(project) },
                    onLongClick = { actionSheetProject = project }
                )
            }
        }
        }
    }
}

@Composable
private fun formatRelativeDate(timestamp: Long): String {
    val diff = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val oneMinute = 60_000L
    val oneHour = 60 * oneMinute
    val oneDay = 24 * oneHour

    val locale = Locale.getDefault()
    val formatter = remember(locale) { SimpleDateFormat("dd/MM HH:mm", locale) }

    return when {
        diff < oneMinute -> stringResource(R.string.editor_relative_just_now)
        diff < oneHour -> stringResource(R.string.editor_relative_minutes, (diff / oneMinute).toInt())
        diff < oneDay -> stringResource(R.string.editor_relative_hours, (diff / oneHour).toInt())
        else -> formatter.format(Date(timestamp))
    }
}
