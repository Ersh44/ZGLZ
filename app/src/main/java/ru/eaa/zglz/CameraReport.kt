package ru.eaa.zglz

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.util.SizeF
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.core.CameraInfo
import java.util.Locale
import kotlin.math.sqrt

/**
 * «Паспорт камеры»: параметры, которые нельзя узнать из спецификации устройства.
 * Показывается на экране и служит шагом 0 плана.
 */
fun buildCameraReport(infos: List<CameraInfo>): String {
    val sb = StringBuilder()
    sb.appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
    sb.appendLine("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
    sb.appendLine("Камер в системе: ${infos.size}")
    infos.forEachIndexed { index, info ->
        val c2 = Camera2CameraInfo.from(info)
        val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
        val focal: FloatArray? =
            c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val sensor: SizeF? =
            c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val minFocus: Float? =
            c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val map = c2.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpeg = map?.getOutputSizes(ImageFormat.JPEG)
            ?.maxByOrNull { it.width.toLong() * it.height.toLong() }

        sb.appendLine()
        sb.appendLine("Камера ${index + 1} (id ${c2.cameraId}, ${facingName(facing)})")
        if (focal != null && focal.isNotEmpty()) {
            sb.appendLine(
                "  фокусные: " +
                    focal.joinToString { f -> String.format(Locale.US, "%.2f", f) } + " мм"
            )
        }
        if (sensor != null) {
            sb.appendLine(
                String.format(Locale.US, "  сенсор: %.2f × %.2f мм", sensor.width, sensor.height)
            )
        }
        if (focal != null && sensor != null && focal.isNotEmpty() &&
            sensor.width > 0f && sensor.height > 0f
        ) {
            val diagonal = sqrt(sensor.width * sensor.width + sensor.height * sensor.height)
            val equivalent = focal[0] * 43.27f / diagonal
            sb.appendLine(String.format(Locale.US, "  экв. 35 мм: %.0f мм", equivalent))
        }
        if (minFocus != null) {
            sb.appendLine(
                "  мин. фокус: " + if (minFocus <= 0f) {
                    "беск."
                } else {
                    String.format(Locale.US, "%.1f dpt (~%.0f см)", minFocus, 100f / minFocus)
                }
            )
        }
        if (jpeg != null) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    "  max JPEG: %d×%d (%.1f МП)",
                    jpeg.width, jpeg.height, jpeg.width * jpeg.height / 1_000_000f
                )
            )
        }
        sb.appendLine(
            "  max zoom: " +
                String.format(Locale.US, "%.1f×", info.zoomState.value?.maxZoomRatio ?: 0f)
        )
    }
    return sb.toString()
}

private fun facingName(facing: Int?): String = when (facing) {
    CameraCharacteristics.LENS_FACING_BACK -> "задняя"
    CameraCharacteristics.LENS_FACING_FRONT -> "передняя"
    else -> "внешняя"
}
