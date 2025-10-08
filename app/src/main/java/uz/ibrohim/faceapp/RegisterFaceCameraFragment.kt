package uz.ibrohim.faceapp

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.util.Size
import android.view.*
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import uz.ibrohim.faceapp.databinding.FragmentRegisterFaceCameraBinding
import java.util.concurrent.Executors

class RegisterFaceCameraFragment : Fragment() {

    private var _binding: FragmentRegisterFaceCameraBinding? = null
    private val binding get() = _binding!!

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val repo = FirebaseRepository()
    private lateinit var faceEmbeddingModel: FaceEmbeddingModel
    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .build()
        )
    }

    private var currentFaceBitmap: Bitmap? = null
    private var isProcessing = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegisterFaceCameraBinding.inflate(inflater, container, false)

        faceEmbeddingModel = FaceEmbeddingModel(requireContext())

        setupButtonListener()
        startCamera()

        return binding.root
    }
    
    private fun setupButtonListener() {
        binding.btnRegister.setOnClickListener {
            registerUser()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().apply {
                setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(480, 640))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                processImageProxy(imageProxy)
            }

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            cameraProvider.bindToLifecycle(viewLifecycleOwner, cameraSelector, preview, imageAnalysis)
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun processImageProxy(imageProxy: ImageProxy) {
        if (_binding == null) {
            imageProxy.close()
            return
        }
        
        val mediaImage = imageProxy.image ?: run {
            imageProxy.close()
            return
        }
        
        val rotation = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (_binding == null) {
                    imageProxy.close()
                    return@addOnSuccessListener
                }
                
                if (faces.isNotEmpty()) {
                    val face = faces[0]
                    val bitmap = imageProxy.toBitmap()
                    currentFaceBitmap = cropFace(bitmap, face.boundingBox)
                    
                    // UI ni main thread da yangilash
                    activity?.runOnUiThread {
                        if (_binding != null) {
                            binding.tvInfo.text = "Yuz topildi! Ma'lumotlarni kiriting va tugmani bosing"
                            binding.btnRegister.isEnabled = true
                        }
                    }
                } else {
                    currentFaceBitmap = null
                    activity?.runOnUiThread {
                        if (_binding != null) {
                            binding.tvInfo.text = "Yuzingizni kameraga qarating"
                            binding.btnRegister.isEnabled = false
                        }
                    }
                }
                imageProxy.close()
            }
            .addOnFailureListener {
                imageProxy.close()
            }
    }
    
    private fun registerUser() {
        if (isProcessing) {
            return
        }
        
        val name = binding.etName.text.toString().trim()
        val surname = binding.etSurname.text.toString().trim()
        val faceBitmap = currentFaceBitmap
        
        // Validations
        when {
            name.length < 2 -> {
                Toast.makeText(requireContext(), "Ism kamida 2 ta harf bo'lishi kerak", Toast.LENGTH_SHORT).show()
                return
            }
            surname.length < 2 -> {
                Toast.makeText(requireContext(), "Familiya kamida 2 ta harf bo'lishi kerak", Toast.LENGTH_SHORT).show()
                return
            }
            faceBitmap == null -> {
                Toast.makeText(requireContext(), "Yuz aniqlanmadi. Kameraga qarang", Toast.LENGTH_SHORT).show()
                return
            }
        }
        
        // Start processing
        isProcessing = true
        binding.btnRegister.isEnabled = false
        binding.tvInfo.text = "Saqlanyabdi..."
        
        // Generate embedding
        val embedding = faceEmbeddingModel.getEmbedding(faceBitmap)
        
        // Check if user already exists and save
        repo.uploadEmbeddingData(name, surname, embedding) { success ->
            requireActivity().runOnUiThread {
                isProcessing = false
                if (success) {
                    Toast.makeText(requireContext(), "Ma'lumot muvaffaqiyatli saqlandi!", Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                } else {
                    Toast.makeText(requireContext(), "Bu foydalanuvchi allaqachon mavjud yoki xatolik yuz berdi", Toast.LENGTH_LONG).show()
                    binding.btnRegister.isEnabled = true
                    binding.tvInfo.text = "Yuz topildi! Ma'lumotlarni kiriting va tugmani bosing"
                }
            }
        }
    }

    private fun cropFace(bitmap: Bitmap, rect: Rect): Bitmap {
        val x = rect.left.coerceAtLeast(0)
        val y = rect.top.coerceAtLeast(0)
        val width = rect.width().coerceAtMost(bitmap.width - x)
        val height = rect.height().coerceAtMost(bitmap.height - y)
        return Bitmap.createBitmap(bitmap, x, y, width, height)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cameraExecutor.shutdown()
        faceDetector.close()
        currentFaceBitmap?.recycle()
        currentFaceBitmap = null
        _binding = null
    }
}