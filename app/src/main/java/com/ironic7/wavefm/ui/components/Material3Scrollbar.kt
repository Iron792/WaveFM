package com.ironic7.wavefm.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Lightweight, zero-recomposition Material 3 Scrollbar modifier for [LazyListState].
 *
 * - Reads [LazyListState.layoutInfo] (`visibleItemsInfo`, `totalItemsCount`,
 *   `viewportStartOffset`, `viewportEndOffset`) strictly inside [drawWithContent] so
 *   60Hz–144Hz scrolling and flinging never trigger recomposition or relayout.
 * - Fades in over [fadeInDurationMs] while scrolling/scrubbing and auto-fades out
 *   after [autoHideDelayMs] of inactivity, with alpha read purely in the Draw phase.
 * - Overlays cleanly on top of full-width lists without squeezing content width, and
 *   supports optional trailing-edge fast-drag scrubbing that yields to normal taps.
 */
@Composable
fun Modifier.material3Scrollbar(
    state: LazyListState,
    thumbColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
    idleThumbColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    thumbWidth: Dp = 4.dp,
    activeThumbWidth: Dp = 5.5.dp,
    minThumbHeight: Dp = 36.dp,
    endPadding: Dp = 4.dp,
    verticalPadding: Dp = 6.dp,
    fadeInDurationMs: Int = 150,
    fadeOutDurationMs: Int = 280,
    autoHideDelayMs: Long = 800L,
    enableScrubbing: Boolean = true,
    scrubHitWidth: Dp = 20.dp,
    onScrubFractionChanged: ((Float?) -> Unit)? = null,
): Modifier {
    val resolvedThumbColor = thumbColor
    val resolvedIdleColor = idleThumbColor
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val thumbWidthPx = remember(density, thumbWidth) { with(density) { thumbWidth.toPx() } }
    val activeThumbWidthPx = remember(density, activeThumbWidth) { with(density) { activeThumbWidth.toPx() } }
    val minThumbHeightPx = remember(density, minThumbHeight) { with(density) { minThumbHeight.toPx() } }
    val endPaddingPx = remember(density, endPadding) { with(density) { endPadding.toPx() } }
    val verticalPaddingPx = remember(density, verticalPadding) { with(density) { verticalPadding.toPx() } }
    val scrubHitWidthPx = remember(density, scrubHitWidth) { with(density) { scrubHitWidth.toPx() } }

    val isVisibleState = remember(state) { mutableStateOf(false) }
    val isScrubbingState = remember(state) { mutableStateOf(false) }
    val latestOnScrubChanged = rememberUpdatedState(onScrubFractionChanged)

    LaunchedEffect(state, autoHideDelayMs) {
        snapshotFlow { state.isScrollInProgress || isScrubbingState.value }
            .distinctUntilChanged()
            .collectLatest { active ->
                if (active) {
                    isVisibleState.value = true
                } else {
                    delay(autoHideDelayMs)
                    isVisibleState.value = false
                }
            }
    }

    // Keep State<Float> object (no `by` delegate) so animation ticks are read strictly inside drawWithContent
    val alphaState = animateFloatAsState(
        targetValue = if (isVisibleState.value) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isVisibleState.value) fadeInDurationMs else fadeOutDurationMs,
        ),
        label = "material3_scrollbar_alpha",
    )

    val scrubModifier = if (enableScrubbing) {
        Modifier.pointerInput(state, scrubHitWidthPx, verticalPaddingPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val viewportWidth = size.width.toFloat()
                // Only engage trailing-edge strip; leave rest of list completely untouched
                if (down.position.x < viewportWidth - scrubHitWidthPx) return@awaitEachGesture

                val layoutInfo = state.layoutInfo
                val totalItems = layoutInfo.totalItemsCount
                if (totalItems <= 1) return@awaitEachGesture

                // Wait for vertical drag slop so taps near the trailing edge (e.g. heart icons) never get eaten
                val dragStart = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                    change.consume()
                } ?: return@awaitEachGesture

                isScrubbingState.value = true
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

                val trackTop = verticalPaddingPx
                val trackHeight = (size.height.toFloat() - verticalPaddingPx * 2f).coerceAtLeast(1f)
                var lastIndex = -1

                fun scrubToY(rawY: Float) {
                    val fraction = ((rawY - trackTop) / trackHeight).coerceIn(0f, 1f)
                    val currentTotal = state.layoutInfo.totalItemsCount
                    if (currentTotal <= 0) return
                    val maxIndex = (currentTotal - 1).coerceAtLeast(0)
                    val targetIndex = (fraction * maxIndex).roundToInt().coerceIn(0, maxIndex)
                    latestOnScrubChanged.value?.invoke(fraction)
                    if (targetIndex != lastIndex) {
                        lastIndex = targetIndex
                        scope.launch {
                            state.scrollToItem(targetIndex)
                        }
                    }
                }

                scrubToY(dragStart.position.y)
                try {
                    verticalDrag(dragStart.id) { change ->
                        change.consume()
                        scrubToY(change.position.y)
                    }
                } finally {
                    isScrubbingState.value = false
                    latestOnScrubChanged.value?.invoke(null)
                }
            }
        }
    } else {
        Modifier
    }

    return this
        .then(scrubModifier)
        .drawWithContent {
            drawContent()

            val currentAlpha = alphaState.value
            if (currentAlpha <= 0.005f) return@drawWithContent

            val layoutInfo = state.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            if (totalItems <= 0 || visibleItems.isEmpty()) return@drawWithContent

            val viewportStart = layoutInfo.viewportStartOffset.toFloat()
            val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
            val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(1f)

            var visibleHeightSum = 0
            for (i in visibleItems.indices) {
                visibleHeightSum += visibleItems[i].size
            }
            val avgItemSize = (visibleHeightSum.toFloat() / visibleItems.size.coerceAtLeast(1))
                .coerceAtLeast(1f)
            val estimatedContentHeight = (avgItemSize * totalItems).coerceAtLeast(viewportHeight)

            // Skip drawing scrollbar if all items already fit inside the viewport
            if (visibleItems.size >= totalItems && estimatedContentHeight <= viewportHeight * 1.02f) {
                return@drawWithContent
            }

            val trackTop = verticalPaddingPx
            val trackBottom = (size.height - verticalPaddingPx).coerceAtLeast(trackTop + 1f)
            val trackHeight = (trackBottom - trackTop).coerceAtLeast(1f)

            val visibleRatio = (viewportHeight / estimatedContentHeight).coerceIn(0f, 1f)
            val thumbHeight = (trackHeight * visibleRatio).coerceIn(minThumbHeightPx, trackHeight * 0.72f)
            val maxThumbTravel = (trackHeight - thumbHeight).coerceAtLeast(0f)

            val firstVisible = visibleItems.first()
            val scrolledPastFirst = (-firstVisible.offset + viewportStart).coerceAtLeast(0f)
            val estimatedScrollOffset = firstVisible.index * avgItemSize + scrolledPastFirst
            val maxScrollOffset = (estimatedContentHeight - viewportHeight).coerceAtLeast(1f)
            val scrollFraction = (estimatedScrollOffset / maxScrollOffset).coerceIn(0f, 1f)

            val isActive = state.isScrollInProgress || isScrubbingState.value
            val width = if (isScrubbingState.value) activeThumbWidthPx else thumbWidthPx
            val radius = width * 0.5f
            val baseColor = if (isActive) resolvedThumbColor else resolvedIdleColor

            drawRoundRect(
                color = baseColor.copy(alpha = baseColor.alpha * currentAlpha),
                topLeft = Offset(
                    x = size.width - endPaddingPx - width,
                    y = trackTop + maxThumbTravel * scrollFraction,
                ),
                size = Size(width = width, height = thumbHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
}

private val ScrubTeardropShape = RoundedCornerShape(
    topStart = 36.dp,
    topEnd = 36.dp,
    bottomStart = 36.dp,
    bottomEnd = 4.dp,
)

/**
 * Optional floating Material 3 Expressive letter bubble displayed ONLY while the user
 * actively scrubs the trailing-edge [material3Scrollbar] on long alphabetical lists.
 * Composes zero nodes at rest or during normal flinging.
 */
@Composable
fun ScrollbarScrubLetterOverlay(
    scrubFraction: Float?,
    sections: List<FastScrollSection>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (sections.isEmpty()) return
    val isVisible = scrubFraction != null
    val activeFraction = scrubFraction ?: 0f
    val activeLetter = remember(activeFraction, sections) {
        val idx = (activeFraction * sections.lastIndex).roundToInt().coerceIn(0, sections.lastIndex)
        sections[idx].letter
    }
    val onAccentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(96.dp)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        val bubbleSize = 68.dp
        val travel = (maxHeight - bubbleSize).coerceAtLeast(0.dp)
        val offsetY = travel * activeFraction

        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(tween(110)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.78f, animationSpec = tween(140)),
            modifier = Modifier.offset(x = 4.dp, y = offsetY),
        ) {
            Surface(
                modifier = Modifier
                    .size(bubbleSize)
                    .testTag("teardrop_fast_scroll_bubble"),
                shape = ScrubTeardropShape,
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
                            fontSize = 28.sp,
                        ),
                        color = onAccentColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
