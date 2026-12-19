package id.agrotik.artembak

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object Qr {
    fun badgeText(id: Int) = "${Rules.QR_PREFIX}$id"

    fun parse(text: String?): Int? =
        text?.takeIf { it.startsWith(Rules.QR_PREFIX) }?.removePrefix(Rules.QR_PREFIX)?.toIntOrNull()

    fun bitmap(text: String, size: Int): Bitmap {
        val m = QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 2),
        )
        val px = IntArray(m.width * m.height)
        for (y in 0 until m.height) for (x in 0 until m.width) {
            px[y * m.width + x] = if (m[x, y]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.RGB_565)
    }
}

/**
 * Membaca setiap frame kamera: hanya bagian tengah (area bidikan) yang dicari QR lencana pemain.
 * Hasilnya: id pemain yang sedang dibidik, atau null.
 */
class TargetAnalyzer(private val onTarget: (Int?) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    private var buf = ByteArray(0)

    /** Lebar area bidikan relatif terhadap sisi pendek gambar. */
    var aimFraction = 0.45f

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val w = image.width
            val h = image.height
            val rowStride = plane.rowStride
            val src = plane.buffer
            if (buf.size != w * h) buf = ByteArray(w * h)
            src.rewind()
            if (rowStride == w) {
                src.get(buf, 0, w * h)
            } else {
                for (row in 0 until h) {
                    src.position(row * rowStride)
                    src.get(buf, row * w, w)
                }
            }
            val side = (minOf(w, h) * aimFraction).toInt()
            val left = (w - side) / 2
            val top = (h - side) / 2
            val source = PlanarYUVLuminanceSource(buf, w, h, left, top, side, side, false)
            val id = try {
                Qr.parse(reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text)
            } catch (e: Exception) {
                null
            } finally {
                reader.reset()
            }
            onTarget(id)
        } finally {
            image.close()
        }
    }
}
