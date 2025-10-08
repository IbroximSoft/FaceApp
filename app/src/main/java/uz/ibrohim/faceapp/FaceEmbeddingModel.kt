package uz.ibrohim.faceapp

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import java.nio.FloatBuffer

class FaceEmbeddingModel(context: Context) {

    private val ortEnv = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val modelBytes = context.assets.open("facenet.onnx").readBytes()
        session = ortEnv.createSession(modelBytes)
    }

    fun getEmbedding(bitmap: Bitmap): FloatArray {
        // Preprocessing: rasmni model uchun tayyorlash
        val inputTensor = preprocess(bitmap)

        // ONNX modeliga kirish: 'image_input' nomli parametrga tensor yuborish
        val result = session.run(mapOf("image_input" to inputTensor))

        // Natijaviy embeddingni qaytarish
        return (result[0].value as Array<FloatArray>)[0]
    }

    private fun preprocess(bitmap: Bitmap): OnnxTensor {
        // Rasmni kerakli o'lchamga keltirish (160x160)
        val resized = Bitmap.createScaledBitmap(bitmap, 160, 160, true)

        // Rasmni tensorga aylantirish uchun zarur bo'lgan massivni yaratish
        val floatValues = FloatArray(160 * 160 * 3)

        // Rasmni rasmning har bir piksellari uchun bo'yoq kanallariga ajratish
        for (y in 0 until 160) {
            for (x in 0 until 160) {
                val pixel = resized.getPixel(x, y)
                val r = ((pixel shr 16) and 0xFF) / 255f
                val g = ((pixel shr 8) and 0xFF) / 255f
                val b = (pixel and 0xFF) / 255f
                val i = (y * 160 + x) * 3
                floatValues[i] = r
                floatValues[i + 1] = g
                floatValues[i + 2] = b
            }
        }

        // Tensorni yaratish (ONNX kutubxonasi uchun)
        val shape = longArrayOf(1, 160, 160, 3)  // Rasmning shakli
        return OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(floatValues), shape)
    }
}