package ru.eaa.zglz

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RegionMathTest {

    @Test
    fun visibleRectAtScaleOneCoversWholeImage() {
        val rect = visibleImageRect(
            screenWidth = 1000f,
            screenHeight = 1000f,
            frameWidth = 1000f,
            frameHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 1000,
            scale = 1f,
            offset = Offset.Zero,
            rotationDegrees = 0f
        )
        assertEquals(0f, rect.left, 0.5f)
        assertEquals(0f, rect.top, 0.5f)
        assertEquals(1000f, rect.right, 0.5f)
        assertEquals(1000f, rect.bottom, 0.5f)
    }

    @Test
    fun visibleRectAtScaleTwoIsQuarterAroundCenter() {
        val rect = visibleImageRect(
            screenWidth = 1000f,
            screenHeight = 1000f,
            frameWidth = 1000f,
            frameHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 1000,
            scale = 2f,
            offset = Offset.Zero,
            rotationDegrees = 0f
        )
        // Видимая четверть 250..750 плюс запас 8%.
        assertEquals(210f, rect.left, 1f)
        assertEquals(210f, rect.top, 1f)
        assertEquals(790f, rect.right, 1f)
        assertEquals(790f, rect.bottom, 1f)
    }

    @Test
    fun panShiftsVisibleRect() {
        val rect = visibleImageRect(
            screenWidth = 1000f,
            screenHeight = 1000f,
            frameWidth = 1000f,
            frameHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 1000,
            scale = 2f,
            offset = Offset(100f, 0f),
            rotationDegrees = 0f
        )
        assertEquals(160f, rect.left, 1f)
        assertEquals(740f, rect.right, 1f)
    }

    @Test
    fun rotationDoesNotChangeRectForSquareImage() {
        val rect = visibleImageRect(
            screenWidth = 1000f,
            screenHeight = 1000f,
            frameWidth = 1000f,
            frameHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 1000,
            scale = 2f,
            offset = Offset.Zero,
            rotationDegrees = 90f
        )
        assertEquals(210f, rect.left, 1f)
        assertEquals(210f, rect.top, 1f)
        assertEquals(790f, rect.right, 1f)
        assertEquals(790f, rect.bottom, 1f)
    }

    @Test
    fun normalOrientationScalesSampledRectToRaw() {
        val raw = displayToRawRect(
            display = Rect(10f, 20f, 110f, 120f),
            orientation = EXIF_NORMAL,
            rawWidth = 400,
            rawHeight = 300,
            displayWidth = 200,
            displayHeight = 150
        )
        assertEquals(IntRect(20, 40, 220, 240), raw)
    }

    @Test
    fun rotate90MapsRect() {
        val raw = displayToRawRect(
            display = Rect(10f, 20f, 60f, 70f),
            orientation = EXIF_ROTATE_90,
            rawWidth = 400,
            rawHeight = 300,
            displayWidth = 150,
            displayHeight = 200
        )
        assertNotNull(raw)
        assertEquals(IntRect(40, 180, 140, 280), raw)
    }

    @Test
    fun rotate180MapsRect() {
        val raw = displayToRawRect(
            display = Rect(10f, 20f, 60f, 70f),
            orientation = EXIF_ROTATE_180,
            rawWidth = 400,
            rawHeight = 300,
            displayWidth = 200,
            displayHeight = 150
        )
        assertEquals(IntRect(280, 160, 380, 260), raw)
    }

    @Test
    fun rotate270MapsRect() {
        val raw = displayToRawRect(
            display = Rect(10f, 20f, 60f, 70f),
            orientation = EXIF_ROTATE_270,
            rawWidth = 400,
            rawHeight = 300,
            displayWidth = 150,
            displayHeight = 200
        )
        assertEquals(IntRect(260, 20, 360, 120), raw)
    }

    @Test
    fun flipOrientationIsNotSupported() {
        val raw = displayToRawRect(
            display = Rect(10f, 20f, 60f, 70f),
            orientation = 2,
            rawWidth = 400,
            rawHeight = 300,
            displayWidth = 200,
            displayHeight = 150
        )
        assertNull(raw)
    }
}
