package com.ironic7.wavefm.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironic7.wavefm.R
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Immutable
enum class GroupedCardPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM,
}

private val SingleGroupedCardShape = RoundedCornerShape(18.dp)
private val TopGroupedCardShape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 18.dp,
    bottomStart = 4.dp,
    bottomEnd = 4.dp,
)
private val MiddleGroupedCardShape = RoundedCornerShape(4.dp)
private val BottomGroupedCardShape = RoundedCornerShape(
    topStart = 4.dp,
    topEnd = 4.dp,
    bottomStart = 18.dp,
    bottomEnd = 18.dp,
)

fun groupedCardPosition(index: Int, count: Int): GroupedCardPosition {
    if (count <= 1) return GroupedCardPosition.SINGLE
    return when (index) {
        0 -> GroupedCardPosition.TOP
        count - 1 -> GroupedCardPosition.BOTTOM
        else -> GroupedCardPosition.MIDDLE
    }
}

fun groupedCardShape(position: GroupedCardPosition): RoundedCornerShape = when (position) {
    GroupedCardPosition.SINGLE -> SingleGroupedCardShape
    GroupedCardPosition.TOP -> TopGroupedCardShape
    GroupedCardPosition.MIDDLE -> MiddleGroupedCardShape
    GroupedCardPosition.BOTTOM -> BottomGroupedCardShape
}

/**
 * Grouped Material 3 Expressive card corner radius helper:
 * 18.dp outer corners for first/last item in a group, 4.dp inner corners for adjacent siblings.
 * Returns pre-allocated static [RoundedCornerShape] singletons for zero allocation during scroll.
 */
fun groupedCardShape(index: Int, count: Int): RoundedCornerShape =
    groupedCardShape(groupedCardPosition(index, count))

/**
 * Prominent Material 3 Expressive Stadium / Pill Play-Pause button (148.dp x 64.dp).
 * Morphs corner radius smoothly between Paused (full pill) and Playing (expressive stadium),
 * with RenderThread press spring feedback and zero drop shadow.
 */
@Composable
fun MorphingPlayPausePill(
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying || isBuffering) 20.dp else 32.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "playPillCorner",
    )
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playPillScale",
    )

    val shape = RoundedCornerShape(cornerRadius)
    val label = stringResource(
        when {
            isBuffering -> R.string.status_buffering
            isPlaying -> R.string.cd_pause
            else -> R.string.cd_play
        }
    )

    Surface(
        modifier = modifier
            .width(148.dp)
            .height(64.dp)
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .testTag("play_pause_button"),
        shape = shape,
        color = accentColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = Pair(isBuffering, isPlaying),
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "morph_play_icon",
            ) { (buffering, playing) ->
                when {
                    buffering -> WaveFmLoader(
                        size = 28.dp,
                        color = contentColor,
                        contentDescription = stringResource(R.string.status_buffering),
                    )
                    playing -> Icon(
                        imageVector = WaveFmIcons.Pause,
                        contentDescription = stringResource(R.string.cd_pause),
                        modifier = Modifier.size(32.dp),
                    )
                    else -> Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
    }
}

/**
 * 48.dp Compact Material 3 Expressive Morphing Action Button.
 * Smoothly animates from a circle (24.dp radius) to a rounded square (14.dp radius)
 * when toggled active, with clean clipped ripples and zero outer box highlight.
 */
@Composable
fun MorphingControlButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    isActive: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    val cornerRadius by animateDpAsState(
        targetValue = if (isActive) 14.dp else 24.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "morphControlCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isActive) {
            accentColor
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(220),
        label = "morphControlBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) {
            onAccentColor
        } else if (isDarkSurface) {
            Color.White.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "morphControlTint",
    )
    val labelTint = if (isActive) {
        accentColor
    } else if (isDarkSurface) {
        Color.White.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "morphControlScale",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    role = Role.Button,
                    onClickLabel = contentDescription,
                    onClick = onClick,
                )
                .testTag(testTag),
            shape = shape,
            color = containerColor,
            border = if (!isActive && isDarkSurface) {
                BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            } else {
                null
            },
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = labelTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Ultra-lightweight one-way right Swipe-to-Tune wrapper for grouped station cards.
 *
 * Uses Compose Foundation's orientation-locked [Orientation.Horizontal] [draggable] modifier
 * so vertical [LazyColumn] flings pass straight through at 120Hz–144Hz with zero velocity
 * competition, zero per-row [Animatable] allocation at rest, and GPU-only [graphicsLayer]
 * translation when actually swiped.
 */
@Composable
fun SwipeToTuneStationCard(
    shape: Shape,
    accentColor: Color,
    onAccentColor: Color,
    onSwipeTune: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val thresholdPx = remember(density) { with(density) { 78.dp.toPx() } }
    val maxDragPx = remember(density) { with(density) { 124.dp.toPx() } }

    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var thresholdCrossed by remember { mutableStateOf(false) }

    val draggableState = rememberDraggableState { delta ->
        val next = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
        if (next != dragOffsetPx) {
            dragOffsetPx = next
            if (!thresholdCrossed && next >= thresholdPx) {
                thresholdCrossed = true
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            } else if (thresholdCrossed && next < thresholdPx * 0.82f) {
                thresholdCrossed = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape),
    ) {
        // Only compose the "Tune In" reveal layer when actively dragged (dragOffsetPx > 0.5f)
        // so it can never bleed behind active cards or add draw cost at rest.
        if (dragOffsetPx > 0.5f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(accentColor),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .graphicsLayer {
                            val progress = (dragOffsetPx / thresholdPx).coerceIn(0f, 1f)
                            alpha = 0.35f + 0.65f * progress
                            val scale = 0.85f + 0.15f * progress
                            scaleX = scale
                            scaleY = scale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = WaveFmIcons.StreamWaves,
                        contentDescription = null,
                        tint = onAccentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_swipe_tune),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = onAccentColor,
                        maxLines = 1,
                    )
                }
            }
        }

        // Foreground card surface — GPU translationX avoids layout passes during swipe
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragOffsetPx }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    startDragImmediately = false,
                    onDragStarted = {
                        thresholdCrossed = false
                    },
                    onDragStopped = {
                        val currentOffset = dragOffsetPx
                        if (currentOffset >= thresholdPx) {
                            val confirmHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                HapticFeedbackConstants.CONFIRM
                            } else {
                                HapticFeedbackConstants.LONG_PRESS
                            }
                            view.performHapticFeedback(confirmHaptic)
                            onSwipeTune()
                        }
                        if (currentOffset > 0f) {
                            animate(
                                initialValue = currentOffset,
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) { value, _ ->
                                dragOffsetPx = value
                            }
                        }
                        thresholdCrossed = false
                    },
                ),
            content = content,
        )
    }
}

@Immutable
data class FastScrollSection(
    val letter: String,
    val listIndex: Int,
)

private val TeardropBubbleShape = RoundedCornerShape(
    topStart = 36.dp,
    topEnd = 36.dp,
    bottomStart = 36.dp,
    bottomEnd = 4.dp,
)

/**
 * Right-edge drag fast-scroller paired with a 72.dp Material 3 Expressive teardrop
 * speech-bubble letter indicator for rapid A-Z navigation across long station or state lists.
 */
@Composable
fun TeardropFastScroller(
    sections: List<FastScrollSection>,
    listState: LazyListState,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (sections.size < 3) return

    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    val fastScrollerCd = stringResource(R.string.cd_fast_scroller)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var activeLetter by remember { mutableStateOf(sections.first().letter) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }

    fun scrollToFraction(rawY: Float) {
        val clamped = (rawY / trackHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        dragFraction = clamped
        val sectionIdx = (clamped * (sections.lastIndex)).roundToInt().coerceIn(0, sections.lastIndex)
        val section = sections[sectionIdx]
        if (section.letter != activeLetter || !isDragging) {
            if (section.letter != activeLetter) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            activeLetter = section.letter
            scope.launch {
                listState.scrollToItem(section.listIndex)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(108.dp)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        val containerHeight = maxHeight
        val bubbleSize = 72.dp
        val bubbleTravel = (containerHeight - bubbleSize).coerceAtLeast(0.dp)
        val bubbleOffsetY = bubbleTravel * dragFraction

        // 72.dp Expressive Teardrop Speech-Bubble Letter Indicator
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(120)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.78f, animationSpec = tween(160)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 4.dp, y = bubbleOffsetY),
        ) {
            Surface(
                modifier = Modifier
                    .size(bubbleSize)
                    .testTag("teardrop_fast_scroll_bubble"),
                shape = TeardropBubbleShape,
                color = accentColor,
                contentColor = onAccentColor,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = activeLetter,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 30.sp,
                        ),
                        color = onAccentColor,
                        maxLines = 1,
                    )
                }
            }
        }

        // Right-edge slim vertical drag rail overlaid at screen edge (does not reserve list width or block heart taps)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(18.dp)
                .onSizeChanged { size ->
                    trackHeightPx = size.height.toFloat().coerceAtLeast(1f)
                }
                .semantics { contentDescription = fastScrollerCd }
                .pointerInput(sections) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            scrollToFraction(offset.y)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            scrollToFraction(change.position.y)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                    )
                }
                .testTag("fast_scroller_rail"),
            contentAlignment = Alignment.TopEnd,
        ) {
            val pillHeight = 40.dp
            val thumbTravelPx = with(LocalDensity.current) {
                (containerHeight - pillHeight).coerceAtLeast(0.dp).toPx()
            }
            val isScrolling by remember(listState) {
                derivedStateOf { listState.isScrollInProgress }
            }
            Box(
                modifier = Modifier
                    .padding(end = 3.dp)
                    .offset {
                        val fraction = if (isDragging) {
                            dragFraction
                        } else {
                            val total = listState.layoutInfo.totalItemsCount.coerceAtLeast(1)
                            (listState.firstVisibleItemIndex.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        }
                        IntOffset(x = 0, y = (thumbTravelPx * fraction).roundToInt())
                    }
                    .width(if (isDragging) 5.dp else 4.dp)
                    .height(pillHeight)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDragging -> accentColor
                            isScrolling -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
                        }
                    ),
            )
        }
    }
}
