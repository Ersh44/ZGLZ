package ru.eaa.zglz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

private val LabelInset = 24.dp
private val StepDelta = 0.02f

@Composable
internal fun ZoomScale(
    label: String,
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val changeZoom by rememberUpdatedState(onZoomChange)
    val currentZoom = zoom.coerceIn(range)
    // Equal travel represents equal relative changes (e.g. 1× to 2× and 2× to 4×).
    val min = range.start
    val factor = if (range.endInclusive > min) range.endInclusive / min else 1f
    val fraction = if (factor > 1f) {
        (ln(currentZoom / min) / ln(factor)).coerceIn(0f, 1f)
    } else {
        0f
    }

    fun zoomAt(progress: Float): Float =
        (min * factor.pow(progress)).coerceIn(range)

    Box(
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
            .pointerInput(range.start, range.endInclusive) {
                var last = fraction
                var wasAtTop = fraction >= 1f
                detectDragGestures(
                    onDragStart = { point ->
                        val progress = progressAt(point.y, size.height, LabelInset.toPx())
                        changeZoom(zoomAt(progress))
                        last = progress
                        wasAtTop = progress >= 1f
                    }
                ) { change, _ ->
                    change.consume()
                    val progress = progressAt(change.position.y, size.height, LabelInset.toPx())
                    changeZoom(zoomAt(progress))
                    val atTop = progress >= 1f
                    if (atTop && !wasAtTop) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (abs(progress - last) >= StepDelta) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    last = progress
                    wasAtTop = atTop
                }
            }
            .pointerInput(range.start, range.endInclusive) {
                detectTapGestures { point ->
                    val progress = progressAt(point.y, size.height, LabelInset.toPx())
                    changeZoom(zoomAt(progress))
                    if (progress <= 0f || progress >= 1f) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = LabelInset.toPx()
            val top = inset
            val bottom = size.height - inset
            val level = bottom - (bottom - top) * fraction
            val radius = CornerRadius(size.width / 2f)
            // Стеклянная колба: светлый градиент от верхнего блика к низу.
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
                ),
                cornerRadius = radius
            )
            // Уровень зума — затемнение от отметки до нижнего края шкалы,
            // без точки и отдельной линии. Подписи «+» и «−» остаются вне заливки.
            if (level < bottom) {
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.38f),
                    topLeft = Offset(0f, level),
                    size = Size(size.width, bottom - level),
                    cornerRadius = radius
                )
            }
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx())
            )
        }
        Text(
            text = "+",
            modifier = Modifier.align(Alignment.TopCenter),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "−",
            modifier = Modifier.align(Alignment.BottomCenter),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun progressAt(y: Float, height: Int, inset: Float): Float {
    val travel = height - 2f * inset
    if (travel <= 0f) return 0f
    return ((height - inset - y) / travel).coerceIn(0f, 1f)
}
