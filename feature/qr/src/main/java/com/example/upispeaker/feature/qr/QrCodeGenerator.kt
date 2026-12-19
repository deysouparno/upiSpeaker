package com.example.upispeaker.feature.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Offline QR bitmap generation with ZXing.
 *
 * Error correction is high so a standee still scans with a smudge or a reflection on it,
 * and the quiet zone is kept small because the surrounding card already provides margin.
 */
object QrCodeGenerator {

    /**
     * @param inkColor module color; defaults to pure black. Any dark color keeps the code
     * scannable as long as the background stays white.
     */
    fun generate(
        payload: String,
        sizePx: Int = 512,
        inkColor: Int = Color.BLACK,
        paperColor: Int = Color.WHITE
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                pixels[y * sizePx + x] = if (matrix[x, y]) inkColor else paperColor
            }
        }
        return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }
}
