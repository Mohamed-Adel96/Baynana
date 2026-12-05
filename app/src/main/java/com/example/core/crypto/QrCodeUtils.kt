package com.example.core.crypto

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter

object QrCodeUtils {

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val dark = Color.parseColor("#5C1F2E")
        val light = Color.parseColor("#FFFDFC")
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) dark else light)
            }
        }
        return bitmap
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val maxDim = 1024
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        return runCatching {
            val source = RGBLuminanceSource(w, h, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            QRCodeReader().decode(binaryBitmap, hints).text
        }.getOrNull()
    }

    fun decodeQrFromYuvLuma(luma: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || luma.size < width * height) return null
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)

        // Try natural orientation first
        decodeOrientation(luma, width, height, hints)?.let { return it }

        // Try 90-degree rotated luma (common CameraX sensor orientation in portrait mode)
        val rotated = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                rotated[x * height + (height - 1 - y)] = luma[y * width + x]
            }
        }
        return decodeOrientation(rotated, height, width, hints)
    }

    private fun decodeOrientation(
        luma: ByteArray,
        width: Int,
        height: Int,
        hints: Map<DecodeHintType, Any>
    ): String? {
        return runCatching {
            val source = PlanarYUVLuminanceSource(
                luma,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            QRCodeReader().decode(binaryBitmap, hints).text
        }.getOrNull()
    }
}
