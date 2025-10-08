package uz.ibrohim.faceapp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import uz.ibrohim.faceapp.databinding.FragmentFaceCameraBinding
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class FaceCameraFragment : Fragment() {

    private var _binding: FragmentFaceCameraBinding? = null
    private val binding get() = _binding!!

    private lateinit var faceDetector: FaceDetector
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val repo = FirebaseRepository()
    private lateinit var faceEmbeddingModel: FaceEmbeddingModel
    private var allUsers: List<User> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFaceCameraBinding.inflate(inflater, container, false)

        // ML Kit yuz aniqlash sozlamalari
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .enableTracking()
            .build()

        faceDetector = FaceDetection.getClient(options)
        faceEmbeddingModel = FaceEmbeddingModel(requireContext())
        
        // Load all users from Firebase at startup
        repo.getAllUsers { users ->
            allUsers = users
        }

        // Check camera permission before starting
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) 
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            binding.tvResult.text = "Camera ruxsati kerak!"
        }

        return binding.root
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                
                // Oldingi barcha use caselarni unbind qilish
                cameraProvider.unbindAll()

                val preview = Preview.Builder().build().apply {
                    setSurfaceProvider(binding.previewView.surfaceProvider)
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    processImageProxy(imageProxy)
                }

                val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                
                // Camera ni lifecycle ga bog'lash
                cameraProvider.bindToLifecycle(viewLifecycleOwner, cameraSelector, preview, imageAnalysis)
                Log.d("CameraDebug", "Camera successfully bound to lifecycle")
                
            } catch (exc: Exception) {
                Log.e("CameraDebug", "Camera binding failed: ${exc.message}")
                binding.tvResult.text = "Camera xatosi: ${exc.message}"
            }

        }, ContextCompat.getMainExecutor(requireContext()))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun processImageProxy(imageProxy: ImageProxy) {
        // Fragment destroy bo'lgan bo'lsa, ishni to'xtat
        if (_binding == null) {
            imageProxy.close()
            return
        }
        
        val mediaImage = imageProxy.image ?: run {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                // Yana bir bor null check
                if (_binding == null) {
                    imageProxy.close()
                    return@addOnSuccessListener
                }
                
                if (faces.isNotEmpty()) {
                    val face: Face = faces[0]
                    val bitmap = imageProxy.toBitmap()
                    val faceBitmap = cropFace(bitmap, face.boundingBox)
                    
                    // Generate embedding for detected face
                    val currentEmbedding = faceEmbeddingModel.getEmbedding(faceBitmap)
                    
                    // Find matching user
                    val matchedUser = findMatchingUser(currentEmbedding)
                    
                    // Main thread da UI update qilish
                    activity?.runOnUiThread {
                        // UI update qilishdan oldin yana null check
                        if (_binding != null) {
                            if (matchedUser != null) {
                                binding.tvResult.text = "Yuz tanildi!"
                                binding.tvUserName.text = "Ism: ${matchedUser.name}"
                                binding.tvUserSurname.text = "Familiya: ${matchedUser.surname}"
                            } else {
                                binding.tvResult.text = "Noma'lum yuz"
                                binding.tvUserName.text = "Ism: -"
                                binding.tvUserSurname.text = "Familiya: -"
                            }
                        }
                    }
                } else {
                    activity?.runOnUiThread {
                        if (_binding != null) {
                            binding.tvResult.text = "Yuz topilmadi"
                            binding.tvUserName.text = "Ism: -"
                            binding.tvUserSurname.text = "Familiya: -"
                        }
                    }
                }
                imageProxy.close()
            }
            .addOnFailureListener {
                activity?.runOnUiThread {
                    if (_binding != null) {
                        binding.tvResult.text = "Xatolik: ${it.message}"
                    }
                }
                imageProxy.close()
            }
    }

    private fun cropFace(bitmap: Bitmap, rect: Rect): Bitmap {
        val x = rect.left.coerceAtLeast(0)
        val y = rect.top.coerceAtLeast(0)
        val width = rect.width().coerceAtMost(bitmap.width - x)
        val height = rect.height().coerceAtMost(bitmap.height - y)
        return Bitmap.createBitmap(bitmap, x, y, width, height)
    }
    
    private fun findMatchingUser(currentEmbedding: FloatArray): User? {
        var bestMatch: User? = null
        var bestSimilarity = 0f
        val threshold = 0.6f // Similarity threshold (adjust as needed)
        
        for (user in allUsers) {
            val similarity = calculateCosineSimilarity(currentEmbedding, user.embedding)
            if (similarity > threshold && similarity > bestSimilarity) {
                bestSimilarity = similarity
                bestMatch = user
            }
        }
        
        return bestMatch
    }
    
    private fun calculateCosineSimilarity(embedding1: FloatArray, embedding2: FloatArray): Float {
        if (embedding1.size != embedding2.size) return 0f
        
        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f
        
        for (i in embedding1.indices) {
            dotProduct += embedding1[i] * embedding2[i]
            norm1 += embedding1[i] * embedding1[i]
            norm2 += embedding2[i] * embedding2[i]
        }
        
        val magnitude = kotlin.math.sqrt(norm1) * kotlin.math.sqrt(norm2)
        return if (magnitude > 0) dotProduct / magnitude else 0f
    }


    override fun onDestroyView() {
        super.onDestroyView()
        
        // Avval camera executorni to'xtat
        cameraExecutor.shutdown()
        
        // Face detectorni yop
        faceDetector.close()
        
        // Binding ni null qil
        _binding = null
    }
}
