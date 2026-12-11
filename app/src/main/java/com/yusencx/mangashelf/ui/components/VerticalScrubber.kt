package com.yusencx.mangashelf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Chrome 风格的垂直快速翻页条：
 * 轨道 10dp，滑块 6dp（拖动时 8dp），滑块最小高度 48dp，点击轨道可直接跳转。
 */
@Composable
fun VerticalScrubber(
    value: Float,
    thumbRatio: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "快速翻页"
) {
    var trackHeightPx by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentValue by rememberUpdatedState(value)
    val currentThumbRatio by rememberUpdatedState(thumbRatio)

    val minThumbPx = with(density) { 48.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx <= 0) {
        minThumbPx
    } else {
        (trackHeightPx * currentThumbRatio.coerceIn(0.02f, 1f))
            .coerceAtLeast(minThumbPx)
            .coerceAtMost(trackHeightPx.toFloat())
    }
    val thumbHeightDp = with(density) { thumbHeightPx.toDp() }
    val travel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
    val thumbTopPx = travel * currentValue.coerceIn(0f, 1f)

    fun seekAt(y: Float) {
        if (trackHeightPx <= 0) return
        val ratio = ((y - thumbHeightPx / 2f) / travel).coerceIn(0f, 1f)
        currentOnSeek(ratio)
    }

    Box(
        modifier = modifier
            .width(28.dp)
            .fillMaxHeight()
            .semantics { contentDescription = label }
            .onSizeChanged { trackHeightPx = it.height }
            .pointerInput(trackHeightPx, thumbHeightPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragging = true
                    seekAt(down.position.y)
                    down.consume()

                    var change = down
                    while (change.pressed) {
                        val event = awaitPointerEvent()
                        change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            seekAt(change.position.y)
                            change.consume()
                        }
                    }
                    dragging = false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(5.dp))
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, thumbTopPx.roundToInt()) }
                .width(if (dragging) 8.dp else 6.dp)
                .height(thumbHeightDp)
                .background(
                    Color.White.copy(alpha = if (dragging) 0.72f else 0.38f),
                    RoundedCornerShape(4.dp)
                )
        )
    }
}
