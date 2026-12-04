package ru.eaa.zglz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.ln
import kotlin.math.pow

private val ThumbRadius = 7.dp
private val TrackInset = 12.dp

@Composable
internal fun ZoomScale(
    label: String,
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val changeZoom by rememberUpdatedState(onZoomChange)
    val currentZoom = zoom.coerceIn(range)
    // Equal travel represents equal relative changes (e.g. 1× to 2× and 2× to 4×).
    val min = range.start
    val factor = range.endInclusive / min
    val fraction = ln(currentZoom / min) / ln(factor)
    fun zoomAt(y: Float, height: Int, inset: Float): Float {
        val travel = height - 2f * inset
        val progress = ((height - inset - y) / travel).coerceIn(0f, 1f)
        return (min * factor.pow(progress)).coerceIn(range)
    }

    Canvas(
        modifier = modifier
            .width(48.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(currentZoom, range)
                setProgress { requested ->
                    val target = requested.coerceIn(range)
                    if (target == currentZoom) false else {
                        changeZoom(target)
                        true
                    }
                }
            }
            .pointerInput(range) {
                val inset = TrackInset.toPx()
                detectTapGestures { point -> changeZoom(zoomAt(point.y, size.height, inset)) }
            }
            .pointerInput(range) {
                val inset = TrackInset.toPx()
                detectDragGestures(
                    onDragStart = { point -> changeZoom(zoomAt(point.y, size.height, inset)) }
                ) { change, _ ->
                    change.consume()
                    changeZoom(zoomAt(change.position.y, size.height, inset))
                }
            }
    ) {
        val x = center.x
        val top = TrackInset.toPx()
        val bottom = size.height - top
        val thumbY = bottom - (bottom - top) * fraction
        val accent = Color(0xFF4DD0E1)
        drawRoundRect(
            color = Color(0x66000000),
            cornerRadius = CornerRadius(size.width / 2f)
        )
        drawLine(Color(0xFF90A4AE), Offset(x, top), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
        repeat(5) { tick ->
            val y = top + (bottom - top) * tick / 4f
            drawLine(Color(0xFFB0BEC5), Offset(x - 4.dp.toPx(), y), Offset(x + 4.dp.toPx(), y), 1.dp.toPx())
        }
        if (thumbY < bottom) {
            drawLine(accent, Offset(x, thumbY), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(accent, ThumbRadius.toPx(), Offset(x, thumbY))
    }
}
