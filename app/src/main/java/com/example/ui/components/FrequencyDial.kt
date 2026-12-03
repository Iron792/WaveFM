package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FmBandConfig
import com.example.model.RadioMode
import com.example.model.RadioStation
import com.example.ui.icons.WaveFmIcons
import com.example.ui.theme.FrequencyMonoLabelStyle

private val ScaleLabels = listOf("88", "92", "96", "100", "104", "108")

/**
 * Interactive FM frequency tuning dial (87.5–108.0 MHz in 0.1 MHz steps) combining
 * a custom Canvas tick scale, station marker beacons, Compose Slider with tactile
 * haptic feedback per 0.1 MHz step, and precision ±0.1 MHz step buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrequencyDial(
    frequencyMhz: Float,
    mode: RadioMode,
    stations: List<RadioStation>,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentStep = FmBandConfig.frequencyToStep(frequencyMhz)
    var lastHapticStep by remember { mutableIntStateOf(currentStep) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val majorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val minorTickColor = MaterialTheme.colorScheme.outlineVariant
    val stationDotColor = MaterialTheme.colorScheme.secondary

    val stationFractions = remember(stations) {
        stations.map { station ->
            (station.frequencyMhz - FmBandConfig.MIN_FREQ_MHZ) /
                (FmBandConfig.MAX_FREQ_MHZ - FmBandConfig.MIN_FREQ_MHZ)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Frequency ruler labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ScaleLabels.forEach { label ->
                Text(
                    text = label,
                    style = FrequencyMonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Custom Canvas scale + overlaid precision Compose Slider
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                ) {
                    val width = size.width
                    val height = size.height
                    val horizontalInset = 10.dp.toPx()
                    val usableWidth = (width - horizontalInset * 2f).coerceAtLeast(1f)
                    val totalTicks = 41 // every 0.5 MHz across 20.5 MHz span

                    // Draw precision radio ruler ticks
                    for (i in 0..totalTicks) {
                        val freq = FmBandConfig.MIN_FREQ_MHZ + i * 0.5f
                        val fraction = (freq - FmBandConfig.MIN_FREQ_MHZ) /
                            (FmBandConfig.MAX_FREQ_MHZ - FmBandConfig.MIN_FREQ_MHZ)
                        val x = horizontalInset + usableWidth * fraction
                        val isWholeTwo = (i % 4 == 1) // 88, 90, 92, ..., 108
                        val isWholeOne = (i % 2 == 1)
                        val tickHeight = when {
                            isWholeTwo -> height * 0.46f
                            isWholeOne -> height * 0.30f
                            else -> height * 0.18f
                        }
                        val strokeWidth = if (isWholeTwo) 2.dp.toPx() else 1.2.dp.toPx()
                        val tickColor = if (isWholeTwo) majorTickColor else minorTickColor

                        drawLine(
                            color = tickColor,
                            start = Offset(x, height * 0.72f - tickHeight),
                            end = Offset(x, height * 0.72f),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round,
                        )
                    }

                    // Draw subtle station indicator beacons in Online mode
                    if (mode == RadioMode.ONLINE) {
                        stationFractions.forEach { fraction ->
                            val dotX = horizontalInset + usableWidth * fraction
                            drawCircle(
                                color = stationDotColor.copy(alpha = 0.85f),
                                radius = 2.6.dp.toPx(),
                                center = Offset(dotX, height * 0.88f),
                            )
                        }
                    }

                    // Draw active vertical tuning needle
                    val needleFraction = (FmBandConfig.snapFrequency(frequencyMhz) - FmBandConfig.MIN_FREQ_MHZ) /
                        (FmBandConfig.MAX_FREQ_MHZ - FmBandConfig.MIN_FREQ_MHZ)
                    val needleX = horizontalInset + usableWidth * needleFraction.coerceIn(0f, 1f)

                    drawLine(
                        color = primaryColor,
                        start = Offset(needleX, 2.dp.toPx()),
                        end = Offset(needleX, height * 0.78f),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = 4.5.dp.toPx(),
                        center = Offset(needleX, height * 0.78f),
                    )
                }

                // Transparent interactive Slider aligned directly over the ruler for 60/120Hz scrubbing
                Slider(
                    value = FmBandConfig.snapFrequency(frequencyMhz),
                    onValueChange = { rawValue ->
                        val snapped = FmBandConfig.snapFrequency(rawValue)
                        val step = FmBandConfig.frequencyToStep(snapped)
                        if (step != lastHapticStep) {
                            lastHapticStep = step
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onScrub(snapped)
                        }
                    },
                    onValueChangeFinished = {
                        onCommit(FmBandConfig.snapFrequency(frequencyMhz))
                    },
                    valueRange = FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ,
                    steps = FmBandConfig.TOTAL_STEPS - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.Transparent,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("frequency_dial_slider")
                        .semantics {
                            contentDescription = "${FmBandConfig.formatFrequency(frequencyMhz)} MHz"
                        },
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Fine 0.1 MHz step controls + band span readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FilledTonalIconButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onStepDown()
                },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("step_down_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.Minus,
                    contentDescription = stringResource(R.string.cd_step_down),
                    modifier = Modifier.size(20.dp),
                )
            }

            Text(
                text = stringResource(R.string.band_range_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FilledTonalIconButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onStepUp()
                },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("step_up_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.Plus,
                    contentDescription = stringResource(R.string.cd_step_up),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
