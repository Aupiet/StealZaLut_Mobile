package com.stealzalut.mobile.ui.screens.studio

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import com.stealzalut.mobile.ui.components.SzlPillBadge
import com.stealzalut.mobile.ui.components.SzlPillStyle
import com.stealzalut.mobile.ui.components.parseHexSafely
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.UnifiedSourceKind

@Immutable
data class ReferenceInfoTarget(
    val id: String,
    val title: String,
    val sourceKind: UnifiedSourceKind,
    val matchScorePercent: Int,
    val paletteHexes: List<String>,
    val lightingTag: String? = null,
    val meanLuma: Float? = null,
    val contrastStd: Float? = null,
    val hasSkinFriendlyPalette: Boolean? = null,
    val filmstripItemId: String? = null,
    val catalogItem: CatalogReferenceItem? = null,
    val remotePhoto: RemoteReferencePhoto? = null
)

/**
 * Long-press inspection sheet matching Figma V4 (`21:320` bottom):
 * Displays match score, source/RAM tier, OKLab palette strip, lighting fingerprint,
 * dual-link UTM Unsplash attribution, and 4 quick actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceInfoBottomSheet(
    target: ReferenceInfoTarget,
    onDismiss: () -> Unit,
    onSaveAsPreset: (ReferenceInfoTarget) -> Unit,
    onPinToSlotA: (ReferenceInfoTarget) -> Unit,
    onEditSliders: (ReferenceInfoTarget) -> Unit,
    onRemoveFromFilmstrip: (String) -> Unit,
    onApplyLook: (ReferenceInfoTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
        modifier = modifier
    ) {
        ReferenceInfoSheetContent(
            target = target,
            onSaveAsPreset = { onSaveAsPreset(target) },
            onPinToSlotA = { onPinToSlotA(target) },
            onEditSliders = { onEditSliders(target) },
            onSecondaryFourthAction = {
                val fsId = target.filmstripItemId
                if (fsId != null) {
                    onRemoveFromFilmstrip(fsId)
                } else {
                    onApplyLook(target)
                }
            }
        )
    }
}

@Composable
fun ReferenceInfoSheetContent(
    target: ReferenceInfoTarget,
    onSaveAsPreset: () -> Unit,
    onPinToSlotA: () -> Unit,
    onEditSliders: () -> Unit,
    onSecondaryFourthAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sourceTagLabel = when (target.sourceKind) {
        UnifiedSourceKind.LOCAL -> stringResource(R.string.explorer_source_tag_local)
        UnifiedSourceKind.R2 -> stringResource(R.string.explorer_source_tag_r2)
        UnifiedSourceKind.UNSPLASH -> stringResource(R.string.explorer_source_tag_unsplash)
        UnifiedSourceKind.PRESET -> stringResource(R.string.studio_live_saved_presets_label)
        UnifiedSourceKind.DEVICE -> stringResource(R.string.studio_live_pick_photo_b)
    }
    val lightingLabel = when (target.lightingTag?.lowercase()) {
        "night" -> stringResource(R.string.explorer_lighting_night)
        "golden" -> stringResource(R.string.explorer_lighting_golden)
        "daylight" -> stringResource(R.string.explorer_lighting_daylight)
        "indoor" -> stringResource(R.string.explorer_lighting_indoor)
        "overcast" -> stringResource(R.string.explorer_lighting_overcast)
        else -> target.lightingTag ?: stringResource(R.string.studio_live_method_look_short)
    }
    val skinText = if (target.hasSkinFriendlyPalette == false) {
        stringResource(R.string.ref_info_skin_neutral)
    } else {
        stringResource(R.string.ref_info_skin_safe)
    }
    val swatches = target.paletteHexes.ifEmpty {
        listOf("#182838", "#345972", "#D97A2B", "#E8B872", "#1B1B2F")
    }.take(5)

    Surface(
        shape = RoundedCornerShape(
            topStart = AppDimens.CornerRadiusDialog,
            topEnd = AppDimens.CornerRadiusDialog
        ),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.szlColors.slotAAccent),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(AppDimens.SpacingSpacious),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(
                        width = AppDimens.DrawerHandleWidth,
                        height = AppDimens.DrawerHandleHeight
                    )
                ) {}
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ref_info_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.ref_info_match_badge, target.matchScorePercent),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.szlColors.success
                )
            }

            Text(
                text = stringResource(R.string.ref_info_source_line, target.title, sourceTagLabel),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.szlColors.slotAAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            target.remotePhoto?.let { photo ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.explorer_photo_by_prefix),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = photo.photographerName.ifBlank { photo.photographerUsername },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(role = Role.Button) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(photo.photographerAttributionUri))
                                    )
                                }
                            }
                    )
                    Text(
                        text = stringResource(R.string.explorer_photo_on_mid),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(R.string.explorer_unsplash_brand),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.clickable(role = Role.Button) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(photo.unsplashReferralUri))
                                )
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                swatches.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(AppDimens.SwatchStripHeight)
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                            .background(parseHexSafely(hex, MaterialTheme.colorScheme.surface))
                    )
                }
            }

            Text(
                text = stringResource(
                    R.string.ref_info_lighting_fingerprint,
                    lightingLabel,
                    target.contrastStd ?: 0.40f,
                    skinText
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                SzlPillBadge(
                    text = stringResource(R.string.ref_info_btn_save_preset),
                    style = SzlPillStyle.ACTIVE_PRIMARY,
                    leadingIcon = MaterialTheme.icons.actionSave,
                    enforceMinTouchTarget = true,
                    onClick = onSaveAsPreset,
                    modifier = Modifier.weight(1f)
                )
                SzlPillBadge(
                    text = stringResource(R.string.ref_info_btn_pin_slot_a),
                    style = SzlPillStyle.INACTIVE,
                    enforceMinTouchTarget = true,
                    onClick = onPinToSlotA,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                SzlPillBadge(
                    text = stringResource(R.string.ref_info_btn_edit_sliders),
                    style = SzlPillStyle.INACTIVE,
                    enforceMinTouchTarget = true,
                    onClick = onEditSliders,
                    modifier = Modifier.weight(1f)
                )
                val fourthText = if (target.filmstripItemId != null) {
                    stringResource(R.string.ref_info_btn_remove)
                } else {
                    stringResource(R.string.ref_info_btn_apply)
                }
                SzlPillBadge(
                    text = fourthText,
                    style = SzlPillStyle.INACTIVE,
                    leadingIcon = if (target.filmstripItemId != null) MaterialTheme.icons.actionClose else MaterialTheme.icons.statusCheck,
                    enforceMinTouchTarget = true,
                    onClick = onSecondaryFourthAction,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                )
            }
        }
    }
}
