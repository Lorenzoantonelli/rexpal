package com.rexpal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

internal const val SWIPE_BACK_COMMIT_FRACTION = 0.28f
internal const val SWIPE_BACK_ANGLE_RATIO = 1.5f
internal const val SWIPE_BACK_FLING_VELOCITY_DP_PER_SEC = 900f
internal const val SWIPE_BACK_MIN_FLING_OFFSET_DP = 24f

internal fun shouldCommitSwipeBack(
    offsetPx: Float,
    widthPx: Float,
    velocityPxPerSec: Float,
    minFlingOffsetPx: Float,
    flingVelocityThresholdPx: Float,
): Boolean {
    if (widthPx <= 0f || offsetPx <= 0f) return false
    if (offsetPx >= widthPx * SWIPE_BACK_COMMIT_FRACTION) return true
    return velocityPxPerSec >= flingVelocityThresholdPx && offsetPx >= minFlingOffsetPx
}

@Stable
class SwipeBackState(
    private val scope: CoroutineScope,
    initialOffsetPx: Float = 0f,
) {
    private val offsetAnim = Animatable(initialOffsetPx)
    var widthPx by mutableFloatStateOf(0f)
        internal set
    var flingThresholdPx by mutableFloatStateOf(2400f)
        internal set
    var minFlingOffsetPx by mutableFloatStateOf(64f)
        internal set
    var predictiveBackProgress by mutableFloatStateOf(0f)
    var isDragging by mutableStateOf(false)
        private set
    var isDismissing by mutableStateOf(false)
        private set

    internal var onCommitStart: ((fromGesture: Boolean) -> Unit)? = null
    internal var onDismissed: (() -> Unit)? = null

    val offsetPx: Float
        get() = offsetAnim.value

    val progress: Float
        get() = if (widthPx > 0f) (offsetAnim.value / widthPx).coerceIn(0f, 1f) else 0f

    val revealProgress: Float
        get() = maxOf(progress, predictiveBackProgress.coerceIn(0f, 1f))

    suspend fun animateEnter() {
        offsetAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }

    fun dragTo(newOffsetPx: Float) {
        if (isDismissing) return
        val max = widthPx.coerceAtLeast(1f)
        val clamped = newOffsetPx.coerceIn(0f, max)
        isDragging = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            offsetAnim.snapTo(clamped)
        }
    }

    fun endDrag(velocityPxPerSec: Float) {
        if (isDismissing) return
        isDragging = false
        val commit = shouldCommitSwipeBack(
            offsetPx = offsetAnim.value,
            widthPx = widthPx,
            velocityPxPerSec = velocityPxPerSec,
            minFlingOffsetPx = minFlingOffsetPx,
            flingVelocityThresholdPx = flingThresholdPx,
        )
        if (commit) {
            dismiss(initialVelocityPxPerSec = velocityPxPerSec.coerceAtLeast(0f), fromGesture = true)
        } else {
            cancelDrag()
        }
    }

    fun cancelDrag() {
        if (isDismissing) return
        isDragging = false
        scope.launch {
            offsetAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    fun dismiss(initialVelocityPxPerSec: Float = 0f, fromGesture: Boolean = false) {
        if (isDismissing) return
        isDismissing = true
        isDragging = false
        onCommitStart?.invoke(fromGesture)
        val target = widthPx
        if (target <= 0f) {
            onDismissed?.invoke()
            return
        }
        scope.launch {
            offsetAnim.animateTo(
                targetValue = target,
                initialVelocity = initialVelocityPxPerSec,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
            onDismissed?.invoke()
        }
    }
}

/**
 * Telegram-style left-to-right global swipe-back card container.
 *
 * Keeps [background] mounted underneath at zero GPU overdraw while fully covered, revealing it
 * with horizontal parallax, dimming scrim, and a left-edge card shadow as the foreground card
 * slides right.
 */
@Composable
fun SwipeBackCardHost(
    showForeground: Boolean,
    isDark: Boolean,
    swipeEnabled: Boolean = true,
    onCommitStart: (fromGesture: Boolean) -> Unit = {},
    onDismissed: () -> Unit,
    background: @Composable () -> Unit,
    foreground: @Composable (SwipeBackState) -> Unit,
) {
    val density = LocalDensity.current
    // Skip the slide-in transition when reopening directly into a restored foreground screen.
    val skipNextEnter = remember { booleanArrayOf(showForeground) }
    var hasEntered by rememberSaveable(showForeground) {
        mutableStateOf(skipNextEnter[0].also { skipNextEnter[0] = false })
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val swipeState = if (showForeground) {
            val initialOffset = if (hasEntered) 0f else widthPx
            val scope = rememberCoroutineScope()
            remember(scope) { SwipeBackState(scope, initialOffsetPx = initialOffset) }.also { state ->
                state.widthPx = widthPx
                state.flingThresholdPx = with(density) { SWIPE_BACK_FLING_VELOCITY_DP_PER_SEC.dp.toPx() }
                state.minFlingOffsetPx = with(density) { SWIPE_BACK_MIN_FLING_OFFSET_DP.dp.toPx() }
                state.onCommitStart = onCommitStart
                state.onDismissed = onDismissed
            }
        } else {
            null
        }

        if (swipeState != null) {
            LaunchedEffect(swipeState) {
                if (!hasEntered) {
                    hasEntered = true
                    swipeState.animateEnter()
                }
            }
        }

        val revealProgress = swipeState?.revealProgress ?: 1f

        // Base screen underneath (parallax + scrim while foreground is sliding away)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (showForeground) {
                        val visible = revealProgress > 0.001f
                        alpha = if (visible) 1f else 0f
                        translationX = if (visible) -widthPx * 0.22f * (1f - revealProgress) else 0f
                    }
                },
        ) {
            background()

            if (showForeground) {
                val maxScrim = if (isDark) 0.44f else 0.24f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (1f - revealProgress).coerceIn(0f, 1f) * maxScrim
                        }
                        .background(Color.Black),
                )
            }
        }

        // Sliding foreground card
        if (showForeground && swipeState != null) {
            val shadowWidth = 20.dp
            val shadowWidthPx = with(density) { shadowWidth.toPx() }
            val shadowMaxAlpha = if (isDark) 0.45f else 0.22f

            // Stationary pointer host so coordinates never jitter while the inner card translates
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(swipeState, swipeEnabled) {
                        if (!swipeEnabled) return@pointerInput
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                            if (swipeState.isDismissing) return@awaitEachGesture
                            val pointerId = down.id
                            val downX = down.position.x
                            val downY = down.position.y
                            var trackingSwipe = false
                            var swipeStartX = downX
                            val velocityTracker = VelocityTracker()

                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                if (event.changes.size > 1) {
                                    if (trackingSwipe) swipeState.cancelDrag()
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    if (trackingSwipe) {
                                        change.consume()
                                        swipeState.endDrag(velocityTracker.calculateVelocity().x)
                                    }
                                    break
                                }
                                if (!trackingSwipe) {
                                    if (change.isConsumed) break
                                    val dx = change.position.x - downX
                                    val dy = change.position.y - downY
                                    if (hypot(dx, dy) > touchSlop) {
                                        if (dx > 0f && dx > abs(dy) * SWIPE_BACK_ANGLE_RATIO) {
                                            trackingSwipe = true
                                            swipeStartX = change.position.x
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            change.consume()
                                            swipeState.dragTo(0f)
                                        } else {
                                            break
                                        }
                                    }
                                } else {
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    change.consume()
                                    swipeState.dragTo((change.position.x - swipeStartX).coerceAtLeast(0f))
                                }
                            }
                        }
                    },
            ) {
                // Left-edge card drop shadow that travels alongside the foreground card
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(shadowWidth)
                        .graphicsLayer {
                            val x = swipeState.offsetPx
                            translationX = x - shadowWidthPx
                            val p = swipeState.progress
                            alpha = if (x > 0.5f) (1f - p).coerceIn(0f, 1f) else 0f
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = shadowMaxAlpha)),
                            ),
                        ),
                )

                // Foreground card itself
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = swipeState.offsetPx
                        },
                ) {
                    foreground(swipeState)

                    // Subtle specular left edge in dark mode so dark-on-dark cards stay crisp
                    if (isDark) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(0.75.dp)
                                .graphicsLayer {
                                    val x = swipeState.offsetPx
                                    alpha = if (x > 0.5f) (1f - swipeState.progress).coerceIn(0f, 1f) * 0.14f else 0f
                                }
                                .background(Color.White),
                        )
                    }
                }
            }
        }
    }
}
