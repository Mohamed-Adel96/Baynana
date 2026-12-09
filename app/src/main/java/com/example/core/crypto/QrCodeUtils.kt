package com.example.core.crypto

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.set
import androidx.core.graphics.toColorInt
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
        val bitmap = createBitmap(sizePx, sizePx)
        val dark = "#5C1F2E".toColorInt()
        val light = "#FFFDFC".toColorInt()
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap[x, y] = if (matrix.get(x, y)) dark else light
            }
        }
        return bitmap
    }

    fun generateQrSvg(content: String, sizePx: Int = 360): String {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        val w = matrix.width
        val h = matrix.height
        val sb = StringBuilder(w * h * 8)
        sb.append(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$sizePx\" height=\"$sizePx\" viewBox=\"0 0 $w $h\" shape-rendering=\"crispEdges\">"
        )
        sb.append("<rect width=\"$w\" height=\"$h\" fill=\"#FFFDFC\" rx=\"2\"/>")
        sb.append("<path fill=\"#5C1F2E\" d=\"")
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (matrix.get(x, y)) {
                    sb.append("M$x,${y}h1v1h-1z")
                }
            }
        }
        sb.append("\"/></svg>")
        return sb.toString()
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val maxDim = 1024
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            bitmap.scale(
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1)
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
