package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smooth, zero-freeze interactive Before / After split comparison canvas.
 *
 * Uses unified pointer-capture semantics (`awaitEachGesture` + `awaitFirstDown` +
 * `PointerEventPass.Initial` pointer tracking) and `rememberUpdatedState` so:
 *  - Parent scroll containers / bottom sheets / pagers never hijack horizontal drags.
 *  - Stale closure state never freezes the slider at 50%.
 *  - Pointer coordinates map directly to `((x) / width).coerceIn(0f, 1f)` on every move event.
 */
@Composable
fun SplitComparisonSlider(
    splitFraction: Float,
    onSplitFractionChange: (Float) -> Unit,
    leftLabel: String = "ORIGINAL",
    rightLabel: String = "EDITED",
    accentColor: Color = Color(0xFFE57A5C),
    modifier: Modifier = Modifier,
    leftContent: @Composable BoxScope.() -> Unit,
    rightContent: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }

    val latestSplit by rememberUpdatedState(splitFraction)
    val latestOnChange by rememberUpdatedState(onSplitFractionChange)

    val handleScale by animateFloatAsState(
        targetValue = if (isDragging) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "split_slider_handle_scale"
    )

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerWidthPx = it.width }
            .pointerInput(Unit) {
                var lastTapTimeMs = 0L
                awaitEachGesture {
                    // Capture initial touch/pointer immediately before parent scroll containers
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    val activePointerId = down.id
                    val now = System.currentTimeMillis()
                    if (now - lastTapTimeMs < 280L) {
                        // Double-tap resets split cleanly to 50%
                        lastTapTimeMs = 0L
                        down.consume()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnChange(0.5f)
                        return@awaitEachGesture
                    }
                    lastTapTimeMs = now

                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val startFraction = (down.position.x / widthPx).coerceIn(0f, 1f)
                    down.consume()
                    isDragging = true
                    latestOnChange(startFraction)
                    var previousFraction = startFraction

                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                                ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val currentWidth = size.width.toFloat().coerceAtLeast(1f)
                            val nextFraction = (change.position.x / currentWidth).coerceIn(0f, 1f)
                            if (abs(nextFraction - previousFraction) > 0.0005f) {
                                if ((previousFraction < 0.5f && nextFraction >= 0.5f) ||
                                    (previousFraction > 0.5f && nextFraction <= 0.5f)
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                previousFraction = nextFraction
                                latestOnChange(nextFraction)
                            }
                        }
                    } finally {
                        isDragging = false
                    }
                }
            }
            .testTag("split_comparison_slider")
    ) {
        // Right / Base layer (Edited / Combined)
        Box(modifier = Modifier.fillMaxSize()) {
            rightContent()
        }

        // Left / Clipped layer (Original) — clipped dynamically on RenderNode with zero layout thrash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val clipRight = (size.width * latestSplit.coerceIn(0f, 1f))
                    clipRect(left = 0f, top = 0f, right = clipRight, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                }
        ) {
            leftContent()
        }

        // Top Labels (ORIGINAL | EDITED) + Percentage pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC0E0E10),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = accentColor.copy(alpha = 0.94f),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Vertical Divider Line + Tactile Circular Handle
        val widthForOffset = containerWidthPx.coerceAtLeast(1)
        val clamped = splitFraction.coerceIn(0f, 1f)
        val dividerCenterX = (widthForOffset * clamped).roundToInt()
        val handleHalfPx = with(density) { 24.dp.roundToPx() }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(48.dp)
                .offset { IntOffset(x = dividerCenterX - handleHalfPx, y = 0) }
                .testTag("split_comparison_handle"),
            contentAlignment = Alignment.Center
        ) {
            // Crisp vertical guide line
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.92f))
            )

            // Tactile draggable circular knob
            Surface(
                shape = CircleShape,
                color = accentColor,
                border = BorderStroke(2.dp, Color.White),
                shadowElevation = if (isDragging) 12.dp else 6.dp,
                modifier = Modifier
                    .size(38.dp)
                    .scale(handleScale)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Compare,
                        contentDescription = "Drag to compare $leftLabel and $rightLabel",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Live split percentage pill when dragging
            if (isDragging) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xE60E0E10),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "${(clamped * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
