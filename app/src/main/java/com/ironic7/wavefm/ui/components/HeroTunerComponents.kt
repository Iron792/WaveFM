package com.ironic7.wavefm.ui.components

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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironic7.wavefm.R
import com.ironic7.wavefm.audio.GenrePalette
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.FmStatusReason
import com.ironic7.wavefm.model.PlaybackState
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import com.ironic7.wavefm.ui.theme.FrequencyDisplayStyle
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val HeroCardShape = RoundedCornerShape(24.dp)
private val HeroFrequencyClipShape = RoundedCornerShape(18.dp)
private val DialogInputShape = RoundedCornerShape(14.dp)
private val JumpQuickPresets = listOf(92.7f, 93.5f, 94.3f, 98.3f, 103.5f)
private val LightHeroCardBase = Color.White

private class HeroCardGradientCache {
    private var cachedTop: Color = Color.Unspecified
    private var cachedBottom: Color = Color.Unspecified
    private var cachedHeight: Float = -1f
    private var cachedBrush: Brush? = null

    fun getBrush(topColor: Color, bottomColor: Color, height: Float): Brush {
        val existing = cachedBrush
        if (existing != null &&
            cachedTop == topColor &&
            cachedBottom == bottomColor &&
            cachedHeight == height
        ) {
            return existing
        }
        val brush = Brush.verticalGradient(
            0f to topColor,
            1f to bottomColor,
            startY = 0f,
            endY = height.coerceAtLeast(1f),
        )
        cachedTop = topColor
        cachedBottom = bottomColor
        cachedHeight = height
        cachedBrush = brush
        return brush
    }
}

@Composable
fun HeroTunerCard(
    radio: RadioControllerState,
    palette: GenrePalette,
    activeAccent: Color,
    isDarkSurface: Boolean,
    onSwitchToOnline: () -> Unit,
    onRetryStream: () -> Unit,
    onFrequencyClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val cardBorderColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.12f)
    } else {
        activeAccent.copy(alpha = 0.22f)
    }
    val frequencyTextColor = if (isDarkSurface) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val noticeSurfaceColor = if (isDarkSurface) {
        Color.Black.copy(alpha = 0.40f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    }
    val noticeBorderColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.14f)
    } else {
        activeAccent.copy(alpha = 0.24f)
    }
    val noticeTextColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.90f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val noticeDotColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    }

    val frequencyFraction = remember(radio.frequencyMhz, radio.isCurrentStationAm) {
        if (radio.isCurrentStationAm) {
            0.5f
        } else {
            ((radio.frequencyMhz - FmBandConfig.MIN_FREQ_MHZ) /
                (FmBandConfig.MAX_FREQ_MHZ - FmBandConfig.MIN_FREQ_MHZ)).coerceIn(0f, 1f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(HeroCardShape)
            .border(
                width = 1.dp,
                color = cardBorderColor,
                shape = HeroCardShape,
            )
            .testTag("hero_tuner_card"),
    ) {
        // Isolated Draw-phase ambient gradient + concentric wave rings (0 recompositions of sibling text/badges)
        HeroConcentricWaveBackdrop(
            palette = palette,
            activeAccent = activeAccent,
            isDarkSurface = isDarkSurface,
            isAnimating = isActive && (radio.isPlaying || radio.isBuffering),
            modifier = Modifier.matchParentSize(),
        )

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
                    isAmStation = radio.isCurrentStationAm,
                    genre = radio.currentStation?.genre,
                    isPlaying = radio.isPlaying,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                )
                if (!showOfflineNotice) {
                    HeroStatusBadge(
                        mode = radio.mode,
                        playbackState = radio.playbackState,
                        offlineReason = radio.offlineStatus.reason,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                    )
                }
            }

            // Centerpiece: crisp tabular frequency readout (isolated so frequency scrubs skip badges/backdrop)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroFrequencyReadout(
                    formattedFrequency = radio.formattedFrequency,
                    isAmStation = radio.isCurrentStationAm,
                    frequencyTextColor = frequencyTextColor,
                    accentColor = activeAccent,
                    onFrequencyClick = onFrequencyClick,
                )

                // Inline contextual notice for Offline hardware / Online error
                AnimatedVisibility(
                    visible = showOfflineNotice || showOnlineError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    if (showOfflineNotice) {
                        Surface(
                            shape = CircleShape,
                            color = noticeSurfaceColor,
                            border = BorderStroke(1.dp, noticeBorderColor),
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
                                    color = noticeTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = noticeDotColor,
                                )
                                TextButton(
                                    onClick = onSwitchToOnline,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("switch_to_online_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.offline_switch_to_online),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = activeAccent,
                                    )
                                }
                            }
                        }
                    } else if (showOnlineError) {
                        Surface(
                            shape = CircleShape,
                            color = noticeSurfaceColor,
                            border = BorderStroke(1.dp, noticeBorderColor),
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
                                    color = noticeTextColor,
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
                                        tint = activeAccent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.error_retry),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeAccent,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom minimalist soundwave & FM scale visualizer
            HeroWaveDialGraphic(
                isPlaying = isActive && radio.isPlaying,
                frequencyFraction = frequencyFraction,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
            )
        }
    }
}

@Composable
private fun HeroConcentricWaveBackdrop(
    palette: GenrePalette,
    activeAccent: Color,
    isDarkSurface: Boolean,
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
) {
    val targetCardTop = if (isDarkSurface) {
        palette.cardTopColor
    } else {
        activeAccent.copy(alpha = 0.14f).compositeOver(LightHeroCardBase)
    }
    val targetCardBottom = if (isDarkSurface) {
        palette.cardBottomColor
    } else {
        activeAccent.copy(alpha = 0.04f).compositeOver(LightHeroCardBase)
    }

    val animatedCardTopState = animateColorAsState(
        targetValue = targetCardTop,
        animationSpec = tween(350),
        label = "heroCardTop",
    )
    val animatedCardBottomState = animateColorAsState(
        targetValue = targetCardBottom,
        animationSpec = tween(350),
        label = "heroCardBottom",
    )
    val cardGradientCache = remember { HeroCardGradientCache() }

    // Draw-phase-only concentric radio wave pulse (zero recompositions/frame; paused when off-tab or backgrounded)
    val ringPulseState: State<Float> = if (isAnimating) {
        val transition = rememberInfiniteTransition(label = "hero_rings")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ringPulse",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Spacer(
        modifier = modifier.drawWithCache {
            // Pre-allocate static strokes & contrast scrim outside the 60–144Hz draw loop (0 allocs/frame)
            val anchorStroke = Stroke(width = 1.25.dp.toPx())
            val ringStrokes = Array(12) { idx ->
                val phase = idx / 11f
                Stroke(width = (1.6f - 0.6f * phase).dp.toPx())
            }
            val scrimBottom = if (isDarkSurface) {
                Color.Black.copy(alpha = 0.28f)
            } else {
                LightHeroCardBase.copy(alpha = 0.35f)
            }
            val scrimTop = if (isDarkSurface) {
                Color.Black.copy(alpha = 0.12f)
            } else {
                Color.Transparent
            }
            val scrimBrush = Brush.verticalGradient(
                0.0f to scrimTop,
                0.55f to Color.Transparent,
                1.0f to scrimBottom,
                startY = 0f,
                endY = size.height.coerceAtLeast(1f),
            )
            val center = Offset(size.width * 0.5f, size.height * 0.46f)
            val minDim = size.minDimension
            val baseRingAlpha = if (isDarkSurface) 0.16f else 0.18f
            val anchorRingAlpha = if (isDarkSurface) 0.11f else 0.13f

            onDrawBehind {
                // 1. Base ambient gradient (cached across steady playback frames)
                drawRect(
                    brush = cardGradientCache.getBrush(
                        topColor = animatedCardTopState.value,
                        bottomColor = animatedCardBottomState.value,
                        height = size.height,
                    ),
                )
                // 2. Animated concentric radio wave rings (zero allocations per frame)
                val pulse = ringPulseState.value
                val ringCount = 3
                for (i in 0 until ringCount) {
                    val phase = (pulse + i.toFloat() / ringCount) % 1f
                    val radius = minDim * (0.24f + phase * 0.58f)
                    val fadeAlpha = (1f - phase).coerceIn(0f, 1f)
                    val strokeIdx = (phase * 11f).roundToInt().coerceIn(0, 11)
                    drawCircle(
                        color = activeAccent.copy(alpha = baseRingAlpha * fadeAlpha),
                        radius = radius,
                        center = center,
                        style = ringStrokes[strokeIdx],
                    )
                }
                // Static anchor halo ring
                drawCircle(
                    color = activeAccent.copy(alpha = anchorRingAlpha),
                    radius = minDim * 0.30f,
                    center = center,
                    style = anchorStroke,
                )
                // 3. Layered vertical contrast scrim so frequency text & badges stay razor-sharp
                drawRect(brush = scrimBrush)
            }
        },
    )
}

@Composable
private fun HeroFrequencyReadout(
    formattedFrequency: String,
    isAmStation: Boolean,
    frequencyTextColor: Color,
    accentColor: Color,
    onFrequencyClick: () -> Unit,
) {
    val view = LocalView.current
    val jumpFreqCd = stringResource(R.string.cd_jump_frequency)
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(HeroFrequencyClipShape)
            .semantics { contentDescription = jumpFreqCd }
            .clickable(
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onFrequencyClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag("frequency_readout"),
    ) {
        Text(
            text = formattedFrequency,
            style = FrequencyDisplayStyle.copy(fontSize = 68.sp, lineHeight = 72.sp),
            color = frequencyTextColor,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(
                if (isAmStation) R.string.unit_khz else R.string.unit_mhz
            ),
            style = FrequencyMonoLabelStyle.copy(fontSize = 15.sp),
            color = accentColor,
            modifier = Modifier.padding(bottom = 13.dp),
        )
    }
}

@Composable
private fun HeroModeBadge(
    mode: RadioMode,
    isAmStation: Boolean,
    genre: String?,
    isPlaying: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
) {
    val modeTag = when {
        mode == RadioMode.OFFLINE -> stringResource(R.string.badge_fm)
        isAmStation -> stringResource(R.string.badge_am)
        else -> stringResource(R.string.badge_live)
    }
    val label = if (mode == RadioMode.ONLINE && !genre.isNullOrBlank()) {
        "$modeTag • ${genre.uppercase(Locale.US)}"
    } else {
        modeTag
    }

    val pillBg = if (isDarkSurface) {
        Color.White.copy(alpha = 0.12f)
    } else {
        accentColor.copy(alpha = 0.12f).compositeOver(MaterialTheme.colorScheme.surface)
    }
    val textColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val idleDotColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }

    Surface(
        shape = CircleShape,
        color = pillBg,
        modifier = Modifier.testTag("hero_mode_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(6.dp)) {
                drawCircle(color = if (isPlaying) accentColor else idleDotColor)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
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
    isDarkSurface: Boolean,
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
    val bgColor = when {
        isActive && isDarkSurface -> accentColor.copy(alpha = 0.20f)
        isActive && !isDarkSurface -> accentColor.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surface)
        isDarkSurface -> Color.White.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = when {
        isActive -> accentColor
        isDarkSurface -> Color.White.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = Modifier.testTag("playback_status_pill"),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun HeroWaveDialGraphic(
    isPlaying: Boolean,
    frequencyFraction: Float,
    accentColor: Color,
    isDarkSurface: Boolean,
    modifier: Modifier = Modifier,
) {
    val neutralBarBase = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onSurface

    // Keep animated phase in State<Float> and read strictly inside Canvas (Draw phase)
    // so 60/90/120/144Hz playback animation triggers ZERO Compose recompositions per frame.
    val phaseState: State<Float> = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "wave_phase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    // Pre-calculate static geometry in drawWithCache so 60–144Hz animation allocates zero objects per frame
    Spacer(
        modifier = modifier.drawWithCache {
            val barCount = 35
            val invBarSpan = 1f / (barCount - 1)
            val spacing = size.width * invBarSpan
            val barWidth = 2.4.dp.toPx()
            val halfBarWidth = barWidth * 0.5f
            val needleWidth = barWidth * 1.45f
            val minBarHeight = 4.dp.toPx()
            val corner = CornerRadius(barWidth, barWidth)
            val maxHeight = size.height

            onDrawBehind {
                val phase = phaseState.value
                val needleIndex = (frequencyFraction * (barCount - 1)).roundToInt().coerceIn(0, barCount - 1)

                for (i in 0 until barCount) {
                    val x = i * spacing
                    val normalizedPos = i * invBarSpan
                    val distanceFromNeedle = abs(normalizedPos - frequencyFraction)
                    val focusWeight = (1f - (distanceFromNeedle * 3.2f)).coerceIn(0.22f, 1f)

                    val barHeight = if (isPlaying) {
                        val wave = 0.5f + 0.5f * sin(phase + i * 0.55f)
                        val harmonic = 0.5f + 0.5f * sin(phase * 1.6f - i * 0.35f)
                        val level = 0.18f + 0.78f * (wave * 0.65f + harmonic * 0.35f) * focusWeight
                        (maxHeight * level).coerceAtLeast(minBarHeight)
                    } else {
                        val isMajor = i % 5 == 0
                        val baseH = if (isMajor) maxHeight * 0.46f else maxHeight * 0.24f
                        if (i == needleIndex) maxHeight * 0.72f else baseH
                    }

                    val isNeedle = i == needleIndex
                    val color = when {
                        isNeedle -> accentColor
                        isPlaying -> neutralBarBase.copy(
                            alpha = if (isDarkSurface) 0.22f + 0.48f * focusWeight else 0.18f + 0.38f * focusWeight,
                        )
                        else -> neutralBarBase.copy(alpha = if (i % 5 == 0) 0.38f else 0.18f)
                    }

                    val top = (maxHeight - barHeight) * 0.5f
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x - halfBarWidth, top),
                        size = Size(if (isNeedle) needleWidth else barWidth, barHeight),
                        cornerRadius = corner,
                    )
                }
            }
        },
    )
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
    enabled: Boolean = true,
    disabledHint: String? = null,
) {
    val view = LocalView.current
    var lastHapticTick by remember { mutableIntStateOf(FmBandConfig.frequencyToStep(frequencyMhz)) }

    val activeTrackBase = if (isDarkSurface) Color.White else accentColor
    val activeTrackColor = if (enabled) activeTrackBase else activeTrackBase.copy(alpha = 0.28f)
    val inactiveTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = if (enabled) 0.16f else 0.10f)
    } else {
        accentColor.copy(alpha = if (enabled) 0.18f else 0.10f)
    }
    val thumbColor = if (enabled) activeTrackBase else activeTrackBase.copy(alpha = 0.35f)
    val endpointColor = if (isDarkSurface) {
        Color.White.copy(alpha = if (enabled) 0.52f else 0.34f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Slider(
            value = frequencyMhz.coerceIn(FmBandConfig.MIN_FREQ_MHZ, FmBandConfig.MAX_FREQ_MHZ),
            enabled = enabled,
            onValueChange = { raw ->
                if (!enabled) return@Slider
                val snapped = FmBandConfig.snapFrequency(raw)
                val tick = FmBandConfig.frequencyToStep(snapped)
                if (tick != lastHapticTick) {
                    lastHapticTick = tick
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                onScrub(snapped)
            },
            onValueChangeFinished = {
                if (!enabled) return@Slider
                onCommit(FmBandConfig.snapFrequency(frequencyMhz))
            },
            valueRange = FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ,
            thumb = {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(thumbColor, CircleShape)
                            .border(
                                width = 2.dp,
                                color = if (isDarkSurface) {
                                    accentColor.copy(alpha = if (enabled) 0.50f else 0.16f)
                                } else {
                                    Color.White.copy(alpha = if (enabled) 0.90f else 0.45f)
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            },
            track = { sliderState ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .drawWithCache {
                                val trackHeight = 4.dp.toPx()
                                val y = (size.height - trackHeight) * 0.5f
                                val radius = CornerRadius(trackHeight * 0.5f, trackHeight * 0.5f)
                                val topLeft = Offset(0f, y)
                                val fullSize = Size(size.width, trackHeight)
                                val rangeSpan = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                                    .coerceAtLeast(0.0001f)
                                onDrawBehind {
                                    val fraction = ((sliderState.value - sliderState.valueRange.start) / rangeSpan)
                                        .coerceIn(0f, 1f)
                                    drawRoundRect(
                                        color = inactiveTrackColor,
                                        topLeft = topLeft,
                                        size = fullSize,
                                        cornerRadius = radius,
                                    )
                                    drawRoundRect(
                                        color = activeTrackColor,
                                        topLeft = topLeft,
                                        size = Size(size.width * fraction, trackHeight),
                                        cornerRadius = radius,
                                    )
                                }
                            },
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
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
            if (!enabled && !disabledHint.isNullOrBlank()) {
                Text(
                    text = disabledHint,
                    style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                    color = accentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("am_slider_locked_hint"),
                )
            }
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
    accentColor: Color,
    isDarkSurface: Boolean,
    onVolumeChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var lastNonZeroVolume by rememberSaveable { mutableFloatStateOf(0.7f) }
    val isMuted = volumeFraction <= 0.01f

    LaunchedEffect(volumeFraction) {
        if (volumeFraction > 0.01f) {
            lastNonZeroVolume = volumeFraction
        }
    }

    val iconColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val activeTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.88f)
    } else {
        accentColor
    }
    val inactiveTrackColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.16f)
    } else {
        accentColor.copy(alpha = 0.18f)
    }
    val volumeSliderCd = stringResource(R.string.cd_volume_slider)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Left speaker icon toggles quick Mute / Unmute (restoring prior volume on second tap)
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (isMuted) {
                    onVolumeChanged(lastNonZeroVolume.coerceIn(0.2f, 1f))
                } else {
                    lastNonZeroVolume = volumeFraction
                    onVolumeChanged(0f)
                }
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("volume_mute_toggle_button"),
        ) {
            Icon(
                imageVector = if (isMuted) WaveFmIcons.VolumeMute else WaveFmIcons.VolumeDown,
                contentDescription = stringResource(
                    if (isMuted) R.string.cd_unmute_audio else R.string.cd_mute_audio
                ),
                tint = if (isMuted) accentColor else iconColor,
                modifier = Modifier.size(19.dp),
            )
        }

        Slider(
            value = volumeFraction.coerceIn(0f, 1f),
            onValueChange = onVolumeChanged,
            valueRange = 0f..1f,
            thumb = {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(activeTrackColor, CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = if (isDarkSurface) {
                                    Color.Black.copy(alpha = 0.25f)
                                } else {
                                    Color.White.copy(alpha = 0.85f)
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            },
            track = { sliderState ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .drawWithCache {
                                val trackHeight = 4.dp.toPx()
                                val y = (size.height - trackHeight) * 0.5f
                                val radius = CornerRadius(trackHeight * 0.5f, trackHeight * 0.5f)
                                val topLeft = Offset(0f, y)
                                val fullSize = Size(size.width, trackHeight)
                                onDrawBehind {
                                    val fraction = sliderState.value.coerceIn(0f, 1f)
                                    drawRoundRect(
                                        color = inactiveTrackColor,
                                        topLeft = topLeft,
                                        size = fullSize,
                                        cornerRadius = radius,
                                    )
                                    drawRoundRect(
                                        color = activeTrackColor,
                                        topLeft = topLeft,
                                        size = Size(size.width * fraction, trackHeight),
                                        cornerRadius = radius,
                                    )
                                }
                            },
                    )
                }
            },
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = volumeSliderCd }
                .testTag("volume_slider"),
        )

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onVolumeChanged((volumeFraction + 0.1f).coerceIn(0f, 1f))
            },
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

@Composable
fun JumpToFrequencyDialog(
    initialFrequencyMhz: Float,
    accentColor: Color,
    onJumpToFrequency: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by remember(initialFrequencyMhz) {
        mutableStateOf(FmBandConfig.formatFrequency(initialFrequencyMhz))
    }
    val parsedFreq = inputText.trim().toFloatOrNull()
    val isValid = parsedFreq != null &&
        parsedFreq in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ
    val showError = inputText.isNotBlank() && !isValid
    val onAccentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.jump_freq_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.jump_freq_dialog_range),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() || it == '.' }) {
                            inputText = raw
                        }
                    },
                    singleLine = true,
                    isError = showError,
                    placeholder = { Text(stringResource(R.string.jump_freq_dialog_hint)) },
                    suffix = {
                        Text(
                            text = stringResource(R.string.unit_mhz),
                            style = FrequencyMonoLabelStyle,
                            color = accentColor,
                        )
                    },
                    supportingText = if (showError) {
                        {
                            Text(
                                text = stringResource(R.string.jump_freq_dialog_invalid),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (isValid) {
                                onJumpToFrequency(FmBandConfig.snapFrequency(parsedFreq))
                            }
                        },
                    ),
                    shape = DialogInputShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    textStyle = FrequencyDisplayStyle.copy(fontSize = 24.sp, lineHeight = 28.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jump_frequency_input"),
                )

                // Quick popular FM presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JumpQuickPresets.forEach { preset ->
                        val label = FmBandConfig.formatFrequency(preset)
                        val isSelected = parsedFreq != null && abs(parsedFreq - preset) < 0.05f
                        Surface(
                            onClick = { inputText = label },
                            shape = CircleShape,
                            color = if (isSelected) {
                                accentColor.copy(alpha = 0.20f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) accentColor else Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("jump_frequency_cancel_button"),
            ) {
                Text(
                    text = stringResource(R.string.dialog_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = {
                    if (isValid) {
                        onJumpToFrequency(FmBandConfig.snapFrequency(parsedFreq))
                    }
                },
                enabled = isValid,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor,
                ),
                modifier = Modifier.testTag("jump_frequency_confirm_button"),
            ) {
                Text(text = stringResource(R.string.jump_freq_dialog_tune))
            }
        },
    )
}
