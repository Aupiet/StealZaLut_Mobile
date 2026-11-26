package com.stealzalut.mobile.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.BasicAdjustmentsModel
import com.stealzalut.mobile.ui.components.SzlBipolarSlider
import com.stealzalut.mobile.ui.theme.ColorCardReference

enum class BasicPanelSection {
    LIGHT,
    COLOR,
    PRESENCE
}

/**
 * V10 Basic Adjustments Develop Panel routed by pole section:
 * - LIGHT: Exposure, Contrast, Highlights, Shadows, Whites, Blacks
 * - COLOR: Temperature, Tint, Vibrance, Saturation
 * - PRESENCE: Texture, Clarity, Dehaze
 */
@Composable
fun EditorBasicPanel(
    basic: BasicAdjustmentsModel,
    onUpdateBasic: ((BasicAdjustmentsModel) -> BasicAdjustmentsModel) -> Unit,
    section: BasicPanelSection = BasicPanelSection.LIGHT,
    modifier: Modifier = Modifier
) {
    val tempGradient = Brush.horizontalGradient(
        listOf(
            ColorCardReference.HistogramBlue.copy(alpha = 0.6f),
            ColorCardReference.NeutralDarkBackground,
            ColorCardReference.HslOrange.copy(alpha = 0.6f)
        )
    )

    val tintGradient = Brush.horizontalGradient(
        listOf(
            ColorCardReference.HistogramGreen.copy(alpha = 0.6f),
            ColorCardReference.NeutralDarkBackground,
            ColorCardReference.HslMagenta.copy(alpha = 0.6f)
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.SpacingSmall),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
    ) {
        when (section) {
            BasicPanelSection.LIGHT -> {
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_exposure),
                    value = basic.exposure,
                    onValueChange = { onUpdateBasic { b -> b.copy(exposure = it) } },
                    min = -5.0f,
                    max = 5.0f,
                    defaultValue = 0.0f,
                    unit = "EV",
                    decimals = 2
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_contrast),
                    value = basic.contrast,
                    onValueChange = { onUpdateBasic { b -> b.copy(contrast = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_highlights),
                    value = basic.highlights,
                    onValueChange = { onUpdateBasic { b -> b.copy(highlights = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_shadows),
                    value = basic.shadows,
                    onValueChange = { onUpdateBasic { b -> b.copy(shadows = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_whites),
                    value = basic.whites,
                    onValueChange = { onUpdateBasic { b -> b.copy(whites = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_blacks),
                    value = basic.blacks,
                    onValueChange = { onUpdateBasic { b -> b.copy(blacks = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
            }
            BasicPanelSection.COLOR -> {
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_temp),
                    value = basic.temp,
                    onValueChange = { onUpdateBasic { b -> b.copy(temp = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f,
                    trackGradient = tempGradient
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_tint),
                    value = basic.tint,
                    onValueChange = { onUpdateBasic { b -> b.copy(tint = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f,
                    trackGradient = tintGradient
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_vibrance),
                    value = basic.vibrance,
                    onValueChange = { onUpdateBasic { b -> b.copy(vibrance = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_saturation),
                    value = basic.saturation,
                    onValueChange = { onUpdateBasic { b -> b.copy(saturation = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
            }
            BasicPanelSection.PRESENCE -> {
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_texture),
                    value = basic.texture,
                    onValueChange = { onUpdateBasic { b -> b.copy(texture = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_clarity),
                    value = basic.clarity,
                    onValueChange = { onUpdateBasic { b -> b.copy(clarity = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
                SzlBipolarSlider(
                    title = stringResource(R.string.slider_dehaze),
                    value = basic.dehaze,
                    onValueChange = { onUpdateBasic { b -> b.copy(dehaze = it) } },
                    min = -100.0f,
                    max = 100.0f,
                    defaultValue = 0.0f
                )
            }
        }
    }
}
