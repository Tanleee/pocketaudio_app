package com.pocketaudio.app.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.max
import kotlin.math.roundToInt

object WallpaperConverter {

    const val TARGET_WIDTH = 240
    const val TARGET_HEIGHT = 320
    const val EXPECTED_RGB565_BYTES = TARGET_WIDTH * TARGET_HEIGHT * 2 // 153,600 bytes

    /**
     * Exact port of `M(rgba, width, height, dither)` from `index.html`:
     * Converts RGBA byte array (4 bytes per pixel: R, G, B, A) into RGB565 little-endian
     * (`width * height * 2` bytes), optionally applying Floyd-Steinberg error diffusion dithering.
     */
    fun rgbaToRgb565Le(
        rgba: ByteArray,
        width: Int = TARGET_WIDTH,
        height: Int = TARGET_HEIGHT,
        dither: Boolean = true
    ): ByteArray {
        val pixelCount = width * height
        require(rgba.size >= pixelCount * 4) {
            "RGBA buffer too small: expected ${pixelCount * 4} bytes, got ${rgba.size}"
        }

        val work = FloatArray(pixelCount * 3)
        for (i in 0 until pixelCount) {
            val srcIdx = i * 4
            val dstIdx = i * 3
            work[dstIdx] = (rgba[srcIdx].toInt() and 0xFF).toFloat()
            work[dstIdx + 1] = (rgba[srcIdx + 1].toInt() and 0xFF).toFloat()
            work[dstIdx + 2] = (rgba[srcIdx + 2].toInt() and 0xFF).toFloat()
        }

        fun clampByte(v: Float): Int {
            return when {
                v < 0f -> 0
                v > 255f -> 255
                else -> v.roundToInt()
            }
        }

        fun diffuseError(x: Int, y: Int, er: Float, eg: Float, eb: Float, weight: Float) {
            if (x < 0 || x >= width || y < 0 || y >= height) return
            val idx = (y * width + x) * 3
            work[idx] += er * weight
            work[idx + 1] += eg * weight
            work[idx + 2] += eb * weight
        }

        val out = ByteArray(pixelCount * 2)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = y * width + x
                val k = p * 3
                val r = clampByte(work[k])
                val g = clampByte(work[k + 1])
                val b = clampByte(work[k + 2])

                val r5 = (r shr 3) and 0x1F
                val g6 = (g shr 2) and 0x3F
                val b5 = (b shr 3) and 0x1F

                if (dither) {
                    val rq = (r5 shl 3) or (r5 shr 2)
                    val gq = (g6 shl 2) or (g6 shr 4)
                    val bq = (b5 shl 3) or (b5 shr 2)

                    val er = (r - rq).toFloat()
                    val eg = (g - gq).toFloat()
                    val eb = (b - bq).toFloat()

                    diffuseError(x + 1, y, er, eg, eb, 7f / 16f)
                    diffuseError(x - 1, y + 1, er, eg, eb, 3f / 16f)
                    diffuseError(x, y + 1, er, eg, eb, 5f / 16f)
                    diffuseError(x + 1, y + 1, er, eg, eb, 1f / 16f)
                }

                val rgb565 = (r5 shl 11) or (g6 shl 5) or b5
                val outIdx = p * 2
                out[outIdx] = (rgb565 and 0xFF).toByte() // Low byte first (little-endian)
                out[outIdx + 1] = ((rgb565 shr 8) and 0xFF).toByte() // High byte second
            }
        }
        return out
    }

    /**
     * Port of `Ee(rgb565Le, width, height)` from `index.html`:
     * Converts RGB565 little-endian bytes back into ARGB_8888 pixels for 16-bit preview rendering.
     */
    fun rgb565LeToArgbPixels(
        rgb565Le: ByteArray,
        width: Int = TARGET_WIDTH,
        height: Int = TARGET_HEIGHT
    ): IntArray {
        val pixelCount = width * height
        require(rgb565Le.size == pixelCount * 2) {
            "Invalid RGB565 size: ${rgb565Le.size}"
        }
        val pixels = IntArray(pixelCount)
        for (i in 0 until pixelCount) {
            val low = rgb565Le[i * 2].toInt() and 0xFF
            val high = rgb565Le[i * 2 + 1].toInt() and 0xFF
            val value = low or (high shl 8)
            val r5 = (value shr 11) and 0x1F
            val g6 = (value shr 5) and 0x3F
            val b5 = value and 0x1F

            val r = (r5 shl 3) or (r5 shr 2)
            val g = (g6 shl 2) or (g6 shr 4)
            val b = (b5 shl 3) or (b5 shr 2)
            pixels[i] = Color.argb(255, r, g, b)
        }
        return pixels
    }

    data class QuantizedWallpaperResult(
        val rgb565Bytes: ByteArray,
        val previewBitmap: Bitmap
    )

    /**
     * Renders the source bitmap into a 240x320 portrait frame using cover scaling, user zoom,
     * and pan offsets (normalized to the 240x320 target coordinate space), then quantizes
     * to RGB565 little-endian (153,600 bytes) and builds a 16-bit preview Bitmap.
     */
    fun cropAndQuantizeBitmap(
        source: Bitmap,
        zoom: Float,
        offsetXNormalized: Float,
        offsetYNormalized: Float,
        dither: Boolean
    ): QuantizedWallpaperResult {
        val cropped = Bitmap.createBitmap(TARGET_WIDTH, TARGET_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cropped)
        canvas.drawColor(Color.rgb(26, 26, 24))

        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val coverScale = max(TARGET_WIDTH / srcW, TARGET_HEIGHT / srcH)
        val totalScale = coverScale * zoom.coerceIn(1f, 5f)

        val scaledW = srcW * totalScale
        val scaledH = srcH * totalScale

        val maxOffsetX = max(0f, (scaledW - TARGET_WIDTH) / 2f)
        val maxOffsetY = max(0f, (scaledH - TARGET_HEIGHT) / 2f)

        val dx = (TARGET_WIDTH - scaledW) / 2f + (offsetXNormalized * maxOffsetX).coerceIn(-maxOffsetX, maxOffsetX)
        val dy = (TARGET_HEIGHT - scaledH) / 2f + (offsetYNormalized * maxOffsetY).coerceIn(-maxOffsetY, maxOffsetY)

        val matrix = Matrix().apply {
            postScale(totalScale, totalScale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(source, matrix, paint)

        val argbPixels = IntArray(TARGET_WIDTH * TARGET_HEIGHT)
        cropped.getPixels(argbPixels, 0, TARGET_WIDTH, 0, 0, TARGET_WIDTH, TARGET_HEIGHT)

        val rgba = ByteArray(TARGET_WIDTH * TARGET_HEIGHT * 4)
        for (i in argbPixels.indices) {
            val c = argbPixels[i]
            val idx = i * 4
            rgba[idx] = ((c shr 16) and 0xFF).toByte()
            rgba[idx + 1] = ((c shr 8) and 0xFF).toByte()
            rgba[idx + 2] = (c and 0xFF).toByte()
            rgba[idx + 3] = 0xFF.toByte()
        }

        val rgb565 = rgbaToRgb565Le(rgba, TARGET_WIDTH, TARGET_HEIGHT, dither)
        check(rgb565.size == EXPECTED_RGB565_BYTES) {
            "RGB565 output must be exactly $EXPECTED_RGB565_BYTES bytes, got ${rgb565.size}"
        }

        val previewPixels = rgb565LeToArgbPixels(rgb565, TARGET_WIDTH, TARGET_HEIGHT)
        val previewBitmap = Bitmap.createBitmap(TARGET_WIDTH, TARGET_HEIGHT, Bitmap.Config.ARGB_8888)
        previewBitmap.setPixels(previewPixels, 0, TARGET_WIDTH, 0, 0, TARGET_WIDTH, TARGET_HEIGHT)

        return QuantizedWallpaperResult(
            rgb565Bytes = rgb565,
            previewBitmap = previewBitmap
        )
    }
}
