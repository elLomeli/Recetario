package com.example.recetario.core.image.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoMathTest {

    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun Int.red() = this shr 16 and 0xFF

    private fun Int.green() = this shr 8 and 0xFF

    private fun Int.blue() = this and 0xFF

    private fun apply(adjustments: PhotoAdjustments, pixel: Int) =
        PhotoMath.apply(PhotoMath.colorMatrix(adjustments), pixel)

    @Test
    fun noAdjustmentsLeaveColorsUntouched() {
        val pixel = rgb(12, 130, 250)

        assertEquals(pixel, apply(PhotoAdjustments(), pixel))
    }

    @Test
    fun levelsStretchEachChannelToTheFullRange() {
        val levels = ChannelLevels(black = 20f, white = 220f)
        val adjustments = PhotoAdjustments(red = levels, green = levels, blue = levels)

        assertEquals(rgb(0, 0, 0), apply(adjustments, rgb(20, 20, 20)))
        assertEquals(rgb(255, 255, 255), apply(adjustments, rgb(220, 220, 220)))
        assertEquals(128, apply(adjustments, rgb(120, 120, 120)).red())
    }

    @Test
    fun contrastKeepsMiddleGrayAndSpreadsTheRest() {
        val adjustments = PhotoAdjustments(contrast = 0.5f)

        assertEquals(rgb(128, 128, 128), apply(adjustments, rgb(128, 128, 128)))
        assertTrue(apply(adjustments, rgb(200, 200, 200)).red() > 200)
        assertTrue(apply(adjustments, rgb(60, 60, 60)).red() < 60)
    }

    @Test
    fun brightnessLiftsEveryChannel() {
        val result = apply(PhotoAdjustments(brightness = 0.5f), rgb(100, 100, 100))

        assertEquals(132, result.red())
        assertEquals(132, result.blue())
    }

    @Test
    fun warmthAddsRedAndRemovesBlue() {
        val result = apply(PhotoAdjustments(warmth = 1f), rgb(100, 100, 100))

        assertTrue(result.red() > 100)
        assertEquals(100, result.green())
        assertTrue(result.blue() < 100)
    }

    @Test
    fun noSaturationTurnsColorsGray() {
        val result = apply(PhotoAdjustments(saturation = -1f), rgb(200, 40, 40))

        assertEquals(result.red(), result.green())
        assertEquals(result.green(), result.blue())
    }

    @Test
    fun adjustmentsAreComposedInOrderWithoutLosingAlpha() {
        val levels = ChannelLevels(black = 50f, white = 150f)
        val adjustments = PhotoAdjustments(red = levels, green = levels, blue = levels, contrast = 1f)
        val translucent = (0x80 shl 24) or (110 shl 16) or (110 shl 8) or 110

        val result = apply(adjustments, translucent)

        assertEquals(0x80, result ushr 24)
        assertEquals(178, result.red())
    }

    @Test
    fun autoAdjustStretchesADimPhoto() {
        val pixels = IntArray(1_000) { i -> val v = 60 + i % 100; rgb(v, v, v) }

        val auto = PhotoMath.autoAdjust(pixels)

        assertEquals(60f, auto.red.black, 1f)
        assertEquals(159f, auto.red.white.coerceAtMost(159f), 1f)
        assertTrue(auto.contrast > 0f)
        assertTrue(auto.saturation > 0f)
        assertTrue(auto.sharpness > 0f)
    }

    @Test
    fun autoAdjustBalancesAColorCast() {
        val pixels = IntArray(1_000) { i -> val v = i % 200; rgb((v + 40).coerceAtMost(255), v, v) }

        val auto = PhotoMath.autoAdjust(pixels)

        assertTrue(auto.red.black > auto.blue.black)
    }

    @Test
    fun autoAdjustLeavesAFlatPhotoLevelsAlone() {
        val auto = PhotoMath.autoAdjust(IntArray(100) { rgb(90, 90, 90) })

        assertEquals(ChannelLevels(), auto.red)
        assertEquals(ChannelLevels(), auto.blue)
    }

    @Test
    fun sharpeningKeepsFlatAreasAndBoostsEdges() {
        val flat = IntArray(25) { rgb(100, 100, 100) }
        assertArrayEquals(flat, PhotoMath.sharpen(flat, 5, 5, 1f))

        val edge = IntArray(25) { i -> if (i % 5 < 2) rgb(50, 50, 50) else rgb(150, 150, 150) }
        val sharpened = PhotoMath.sharpen(edge, 5, 5, 0.5f)
        assertTrue(sharpened[1 * 5 + 1].red() < 50)
        assertTrue(sharpened[1 * 5 + 2].red() > 150)
        assertArrayEquals(edge, PhotoMath.sharpen(edge, 5, 5, 0f))
    }

    @Test
    fun cropKeepsAFourToThreeFrameAlongTheChosenPosition() {
        assertEquals(CropRect(0, 0, 400, 300), PhotoMath.cropRect(600, 300, 0f))
        assertEquals(CropRect(200, 0, 400, 300), PhotoMath.cropRect(600, 300, 1f))
        assertEquals(CropRect(0, 150, 400, 300), PhotoMath.cropRect(400, 600, 0.5f))
        assertEquals(CropRect(0, 0, 400, 300), PhotoMath.cropRect(400, 300, 0.5f))
    }

    @Test
    fun rotatingFourTimesReturnsToTheStart() {
        var adjustments = PhotoAdjustments()
        repeat(4) { adjustments = adjustments.rotated() }

        assertEquals(0, adjustments.quarterTurns)
    }

    @Test
    fun automaticEnhancementKeepsTheFraming() {
        val framed = PhotoAdjustments(quarterTurns = 1, cropToFourThree = true, cropPosition = 0.2f, brightness = 0.4f)

        val result = framed.withAuto(PhotoAdjustments(contrast = 0.1f))

        assertEquals(1, result.quarterTurns)
        assertTrue(result.cropToFourThree)
        assertEquals(0.2f, result.cropPosition)
        assertEquals(0f, result.brightness)
        assertEquals(0.1f, result.contrast)
    }
}
