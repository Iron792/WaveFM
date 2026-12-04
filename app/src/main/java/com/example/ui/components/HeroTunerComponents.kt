package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.GenrePalette
import com.example.model.FmBandConfig
import com.example.model.FmStatusReason
import com.example.model.PlaybackState
import com.example.model.RadioControllerState
import com.example.model.RadioMode
import com.example.ui.icons.WaveFmIcons
import com.example.ui.theme.FrequencyDisplayStyle
import com.example.ui.theme.FrequencyMonoLabelStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val HeroCardShape = RoundedCornerShape(24.dp)

@Composable
fun HeroTunerCard(
    radio: RadioControllerState,
    palette: GenrePalette,
    onSwitchToOnline: () -> Unit,
    onRetryStream: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedCardTop by animateColorAsState(
        targetValue = palette.cardTopColor,
        animationSpec = tween(420),
        label = "heroCardTop",
    )
    val animatedCardBottom by animateColorAsState(
        targetValue = palette.cardBottomColor,
        animationSpec = tween(420),
        label = "heroCardBottom",
    )
    val animatedAccent by animateColorAsState(
        targetValue = palette.accentColor,
        animationSpec = tween(420),
        label = "heroAccent",
    )

    val frequencyFraction = remember(radio.frequencyMhz) {
        ((radio.frequencyMhz - FmBandConfig.MIN_FREQ_MHZ) /
            (FmBandConfig.MAX_FREQ_MHZ - FmBandConfig.MIN_FREQ_MHZ)).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(HeroCardShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(animatedCardTop, animatedCardBottom),
                ),
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = HeroCardShape,
            )
            .testTag("hero_tuner_card"),
    ) {
        // Subtle ambient acoustic rings behind the frequency readout
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.45f)
            val baseRadius = size.minDimension * 0.34f
            drawCircle(
                color = animatedAccent.copy(alpha = 0.10f),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawCircle(
                color = animatedAccent.copy(alpha = 0.06f),
                radius = baseRadius * 1.38f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val showOfflineNotice = radio.mode == RadioMode.OFFLINE &&
                radio.offlineStatus.reason != FmStatusReason.READY
            val showOnlineError = radio.mode == RadioMode.ONLINE &&
                radio.playbackState == PlaybackState.ERROR

            // Top bar: LIVE / FM pill on left; hide top-right status pill when center offline warning is active
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroModeBadge(
                    mode = radio.mode,
                    genre = radio.currentStation?.genre,
                    isPlaying = radio.isPlaying,
                    accentColor = animatedAccent,
                )
                if (!showOfflineNotice) {
                    HeroStatusBadge(
                        mode = radio.mode,
                        playbackState = radio.playbackState,
                        offlineReason = radio.offlineStatus.reason,
                        accentColor = animatedAccent,
                    )
                }
            }

            // Centerpiece: crisp tabular frequency readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.testTag("frequency_readout"),
                ) {
                    Text(
                        text = radio.formattedFrequency,
                        style = FrequencyDisplayStyle.copy(fontSize = 68.sp, lineHeight = 72.sp),
                        color = Color.White,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.unit_mhz),
                        style = FrequencyMonoLabelStyle.copy(fontSize = 15.sp),
                        color = animatedAccent,
                        modifier = Modifier.padding(bottom = 13.dp),
                    )
                }

                // Inline contextual notice for Offline hardware / Online error
                AnimatedVisibility(
                    visible = showOfflineNotice || showOnlineError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    if (showOfflineNotice) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.testTag("offline_notice_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (radio.offlineStatus.reason == FmStatusReason.ANTENNA_REQUIRED) {
                                            R.string.status_no_antenna
                                        } else {
                                            R.string.status_no_hardware
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.45f),
                                )
                                TextButton(
                                    onClick = onSwitchToOnline,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("switch_to_online_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.offline_switch_to_online),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = animatedAccent,
                                    )
                                }
                            }
                        }
                    } else if (showOnlineError) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.38f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.testTag("online_error_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = radio.errorMessage ?: stringResource(R.string.error_stream_unavailable),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(
                                    onClick = onRetryStream,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("retry_stream_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = animatedAccent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.error_retry),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = animatedAccent,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom minimalist soundwave & FM scale visualizer
            HeroWaveDialGraphic(
                isPlaying = radio.isPlaying,
                frequencyFraction = frequencyFraction,
                accentColor = animatedAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
            )
        }
    }
}

@Composable
private fun HeroModeBadge(
    mode: RadioMode,
    genre: String?,
    isPlaying: Boolean,
    accentColor: Color,
) {
    val modeTag = if (mode == RadioMode.ONLINE) {
        stringResource(R.string.badge_live)
    } else {
        stringResource(R.string.badge_fm)
    }
    val label = if (mode == RadioMode.ONLINE && !genre.isNullOrBlank()) {
        "$modeTag • ${genre.uppercase(Locale.US)}"
    } else {
        modeTag
    }

    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.12f),
        modifier = Modifier.testTag("hero_mode_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(6.dp)) {
                drawCircle(color = if (isPlaying) accentColor else Color.White.copy(alpha = 0.5f))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HeroStatusBadge(
    mode: RadioMode,
    playbackState: PlaybackState,
    offlineReason: FmStatusReason,
    accentColor: Color,
) {
    val labelRes = when {
        mode == RadioMode.OFFLINE && offlineReason == FmStatusReason.ANTENNA_REQUIRED ->
            R.string.status_no_antenna
        mode == RadioMode.OFFLINE && offlineReason == FmStatusReason.HARDWARE_UNSUPPORTED ->
            R.string.status_no_hardware
        playbackState == PlaybackState.PLAYING -> R.string.status_playing
        playbackState == PlaybackState.BUFFERING -> R.string.status_buffering
        playbackState == PlaybackState.SEEKING -> R.string.status_seeking
        playbackState == PlaybackState.ERROR -> R.string.status_error
        playbackState == PlaybackState.PAUSED -> R.string.status_paused
        else -> R.string.status_stopped
    }

    val isActive = playbackState == PlaybackState.PLAYING || playbackState == PlaybackState.BUFFERING

    Surface(
        shape = CircleShape,
        color = if (isActive) accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f),
        modifier = Modifier.testTag("playback_status_pill"),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) accentColor else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun HeroWaveDialGraphic(
    isPlaying: Boolean,
    frequencyFraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val phase = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "wave_phase")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val barCount = 35
        val spacing = size.width / (barCount - 1)
        val barWidth = 2.4.dp.toPx()
        val maxHeight = size.height
        val needleIndex = (frequencyFraction * (barCount - 1)).roundToInt().coerceIn(0, barCount - 1)

        for (i in 0 until barCount) {
            val x = i * spacing
            val normalizedPos = i.toFloat() / (barCount - 1)
            val distanceFromNeedle = abs(normalizedPos - frequencyFraction)
            val focusWeight = (1f - (distanceFromNeedle * 3.2f)).coerceIn(0.22f, 1f)

            val barHeight = if (isPlaying) {
                val wave = 0.5f + 0.5f * sin(phase + i * 0.55f)
                val harmonic = 0.5f + 0.5f * sin(phase * 1.6f - i * 0.35f)
                val level = (0.18f + 0.78f * (wave * 0.65f + harmonic * 0.35f) * focusWeight)
                (maxHeight * level).coerceAtLeast(4.dp.toPx())
            } else {
                val isMajor = i % 5 == 0
                val baseH = if (isMajor) maxHeight * 0.46f else maxHeight * 0.24f
                if (i == needleIndex) maxHeight * 0.72f else baseH
            }

            val isNeedle = i == needleIndex
            val color = when {
                isNeedle -> accentColor
                isPlaying -> Color.White.copy(alpha = 0.22f + 0.48f * focusWeight)
                else -> Color.White.copy(alpha = if (i % 5 == 0) 0.42f else 0.20f)
            }

            val top = (maxHeight - barHeight) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x - barWidth / 2f, top),
                size = Size(if (isNeedle) barWidth * 1.45f else barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth, barWidth),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleekFrequencySlider(
    frequencyMhz: Float,
    accentColor: Color,
    isDarkSurface: Boolean,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var lastHapticTick by remember { mutableIntStateOf(FmBandConfig.frequencyToStep(frequencyMhz)) }

    val activeTrackColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.primary
    val inactiveTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }
    val thumbColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.primary
    val endpointColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Slider(
            value = frequencyMhz.coerceIn(FmBandConfig.MIN_FREQ_MHZ, FmBandConfig.MAX_FREQ_MHZ),
            onValueChange = { raw ->
                val snapped = FmBandConfig.snapFrequency(raw)
                val tick = FmBandConfig.frequencyToStep(snapped)
                if (tick != lastHapticTick) {
                    lastHapticTick = tick
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                onScrub(snapped)
            },
            onValueChangeFinished = {
                onCommit(FmBandConfig.snapFrequency(frequencyMhz))
            },
            valueRange = FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(thumbColor, CircleShape)
                        .border(2.dp, accentColor.copy(alpha = 0.45f), CircleShape),
                )
            },
            track = { sliderState ->
                val fraction = ((sliderState.value - sliderState.valueRange.start) /
                    (sliderState.valueRange.endInclusive - sliderState.valueRange.start))
                    .coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                ) {
                    val trackHeight = 3.dp.toPx()
                    val y = (size.height - trackHeight) / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    drawRoundRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = activeTrackColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width * fraction, trackHeight),
                        cornerRadius = radius,
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .testTag("frequency_slider"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = FmBandConfig.formatFrequency(FmBandConfig.MIN_FREQ_MHZ),
                style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                color = endpointColor,
            )
            Text(
                text = FmBandConfig.formatFrequency(FmBandConfig.MAX_FREQ_MHZ),
                style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                color = endpointColor,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineVolumeSlider(
    volumeFraction: Float,
    isDarkSurface: Boolean,
    onVolumeChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val activeTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
    }
    val inactiveTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }
    val volumeSliderCd = stringResource(R.string.cd_volume_slider)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = { onVolumeChanged((volumeFraction - 0.1f).coerceIn(0f, 1f)) },
            modifier = Modifier
                .size(48.dp)
                .testTag("volume_down_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.VolumeDown,
                contentDescription = stringResource(R.string.cd_volume_down),
                tint = iconColor,
                modifier = Modifier.size(19.dp),
            )
        }

        Slider(
            value = volumeFraction.coerceIn(0f, 1f),
            onValueChange = onVolumeChanged,
            valueRange = 0f..1f,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(activeTrackColor, CircleShape),
                )
            },
            track = { sliderState ->
                val fraction = sliderState.value.coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                ) {
                    val trackHeight = 3.dp.toPx()
                    val y = (size.height - trackHeight) / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    drawRoundRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = activeTrackColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width * fraction, trackHeight),
                        cornerRadius = radius,
                    )
                }
            },
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .semantics { contentDescription = volumeSliderCd }
                .testTag("volume_slider"),
        )

        IconButton(
            onClick = { onVolumeChanged((volumeFraction + 0.1f).coerceIn(0f, 1f)) },
            modifier = Modifier
                .size(48.dp)
                .testTag("volume_up_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.VolumeUp,
                contentDescription = stringResource(R.string.cd_volume_up),
                tint = iconColor,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}
