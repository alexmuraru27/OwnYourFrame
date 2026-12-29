package io.github.alexmuraru27.ownyourframe.settings

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object QrCode
{
    /** Black-on-white QR code of [text], [size] pixels square, without a quiet zone (the view adds padding). */
    fun render(text: String, size: Int): Bitmap
    {
        val hints = mapOf(EncodeHintType.MARGIN to 0)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size)
        {
            for (x in 0 until size)
            {
                var color = Color.WHITE
                if (matrix.get(x, y))
                {
                    color = Color.BLACK
                }
                pixels[y * size + x] = color
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565)
    }
}
