package uz.ibrohim.faceapp.utils

import android.graphics.Bitmap
import androidx.core.graphics.scale
import androidx.core.graphics.get

object FaceUtils {

    fun compareBitmaps(bmp1: Bitmap, bmp2: Bitmap): Boolean {
        val resized1 = bmp1.scale(100, 100)
        val resized2 = bmp2.scale(100, 100)

        val hist1 = getHistogram(resized1)
        val hist2 = getHistogram(resized2)

        val similarity = cosineSimilarity(hist1, hist2)

        return similarity > 0.95 // threshold — sozlab ko‘r
    }

    private fun getHistogram(bitmap: Bitmap): FloatArray {
        val hist = FloatArray(256)
        for (x in 0 until bitmap.width) {
            for (y in 0 until bitmap.height) {
                val pixel = bitmap[x, y]
                val gray = ((pixel shr 16 and 0xff) * 0.3f +
                        (pixel shr 8 and 0xff) * 0.59f +
                        (pixel and 0xff) * 0.11f).toInt()
                hist[gray]++
            }
        }
        val total = bitmap.width * bitmap.height
        return hist.map { it / total }.toFloatArray()
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        return if (normA != 0f && normB != 0f) {
            dot / (Math.sqrt(normA.toDouble() * normB).toFloat())
        } else 0f
    }
}