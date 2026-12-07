package ru.eaa.zglz

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

internal const val EXIF_NORMAL = 1
internal const val EXIF_ROTATE_180 = 3
internal const val EXIF_ROTATE_90 = 6
internal const val EXIF_ROTATE_270 = 8

internal data class IntRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Прямоугольник исходного изображения, видимый на экране при текущем
 * масштабе, сдвиге и повороте. Координаты — в системе уже повёрнутого
 * по EXIF базового битмапа.
 */
internal fun visibleImageRect(
    screenWidth: Float,
    screenHeight: Float,
    frameWidth: Float,
    frameHeight: Float,
    imageWidth: Int,
    imageHeight: Int,
    scale: Float,
    offset: Offset,
    rotationDegrees: Float
): Rect {
    if (imageWidth <= 0 || imageHeight <= 0 || scale <= 0f) {
        return Rect(0f, 0f, imageWidth.coerceAtLeast(0).toFloat(), imageHeight.coerceAtLeast(0).toFloat())
    }
    val fit = min(frameWidth / imageWidth, frameHeight / imageHeight)
    if (fit <= 0f) return Rect(0f, 0f, imageWidth.toFloat(), imageHeight.toFloat())

    // Compose поворачивает по часовой стрелке; обратное преобразование — на -угол.
    val radians = rotationDegrees * PI.toFloat() / 180f
    val c = cos(radians)
    val s = sin(radians)
    val halfW = screenWidth / 2f
    val halfH = screenHeight / 2f
    val corners = arrayOf(
        Offset(0f, 0f),
        Offset(screenWidth, 0f),
        Offset(0f, screenHeight),
        Offset(screenWidth, screenHeight)
    )

    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (corner in corners) {
        val vx = (corner.x - halfW - offset.x) / scale
        val vy = (corner.y - halfH - offset.y) / scale
        val qx = vx * c + vy * s
        val qy = -vx * s + vy * c
        val ix = imageWidth / 2f + qx / fit
        val iy = imageHeight / 2f + qy / fit
        if (ix < minX) minX = ix
        if (ix > maxX) maxX = ix
        if (iy < minY) minY = iy
        if (iy > maxY) maxY = iy
    }

    val marginX = (maxX - minX) * 0.08f
    val marginY = (maxY - minY) * 0.08f
    return Rect(
        left = (minX - marginX).coerceIn(0f, imageWidth.toFloat()),
        top = (minY - marginY).coerceIn(0f, imageHeight.toFloat()),
        right = (maxX + marginX).coerceIn(0f, imageWidth.toFloat()),
        bottom = (maxY + marginY).coerceIn(0f, imageHeight.toFloat())
    )
}

/**
 * Переводит прямоугольник из системы EXIF-повёрнутого базового битмапа
 * в координаты исходного JPEG. displayWidth/displayHeight — размеры
 * базового (уменьшенного) битмапа, rawWidth/rawHeight — исходника.
 */
internal fun displayToRawRect(
    display: Rect,
    orientation: Int,
    rawWidth: Int,
    rawHeight: Int,
    displayWidth: Int,
    displayHeight: Int
): IntRect? {
    if (rawWidth <= 0 || rawHeight <= 0 || displayWidth <= 0 || displayHeight <= 0) return null

    val fullWidth = if (orientation == EXIF_ROTATE_90 || orientation == EXIF_ROTATE_270) rawHeight else rawWidth
    val fullHeight = if (orientation == EXIF_ROTATE_90 || orientation == EXIF_ROTATE_270) rawWidth else rawHeight
    val scaleX = fullWidth.toFloat() / displayWidth
    val scaleY = fullHeight.toFloat() / displayHeight

    val left = floor(display.left * scaleX).toInt()
    val top = floor(display.top * scaleY).toInt()
    val right = ceil(display.right * scaleX).toInt()
    val bottom = ceil(display.bottom * scaleY).toInt()
    if (right <= left || bottom <= top) return null

    val mapped = when (orientation) {
        EXIF_NORMAL -> IntRect(left, top, right, bottom)
        EXIF_ROTATE_90 -> IntRect(top, rawHeight - right, bottom, rawHeight - left)
        EXIF_ROTATE_180 -> IntRect(rawWidth - right, rawHeight - bottom, rawWidth - left, rawHeight - top)
        EXIF_ROTATE_270 -> IntRect(rawWidth - bottom, left, rawWidth - top, right)
        else -> return null
    }

    val clamped = IntRect(
        mapped.left.coerceIn(0, rawWidth),
        mapped.top.coerceIn(0, rawHeight),
        mapped.right.coerceIn(0, rawWidth),
        mapped.bottom.coerceIn(0, rawHeight)
    )
    return if (clamped.width > 0 && clamped.height > 0) clamped else null
}
