package uz.ibrohim.faceapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.*
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import uz.ibrohim.faceapp.databinding.FragmentHomeBinding

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val REQUEST_CAMERA_PERMISSION = 100
    private var pendingNavigationId: Int? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)

        binding.btnRegister.setOnClickListener {
            if (checkCameraPermission()) {
                findNavController().navigate(R.id.action_home_to_register)
            } else {
                pendingNavigationId = R.id.action_home_to_register
            }
        }

        binding.btnScan.setOnClickListener {
            if (checkCameraPermission()) {
                findNavController().navigate(R.id.action_home_to_faceCamera)
            } else {
                pendingNavigationId = R.id.action_home_to_faceCamera
            }
        }

        return binding.root
    }

    private fun checkCameraPermission(): Boolean {
        val permission = Manifest.permission.CAMERA
        val granted = ContextCompat.checkSelfPermission(requireContext(), permission) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            requestPermissions(arrayOf(permission), REQUEST_CAMERA_PERMISSION)
        }

        return granted
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(requireContext(), "Ruxsat berildi", Toast.LENGTH_SHORT).show()
                pendingNavigationId?.let { findNavController().navigate(it) }
                pendingNavigationId = null
            } else {
                Toast.makeText(requireContext(), "Kamera uchun ruxsat kerak", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}