package com.app.testservice.lock

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.app.testservice.databinding.FragmentLockBinding
import com.app.testservice.service.LockService

class LockFragment : Fragment() {

    private var _binding: FragmentLockBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnSetupPattern.setOnClickListener {
            startActivity(Intent(requireContext(), SetupPatternActivity::class.java))
        }

        binding.btnSelectApps.setOnClickListener {
            startActivity(Intent(requireContext(), AppSelectionActivity::class.java))
        }

        binding.btnStartLockService.setOnClickListener {
            val prefs = requireContext().getSharedPreferences("LockPrefs", Context.MODE_PRIVATE)
            val savedPattern = prefs.getString("PATTERN_PASSWORD", null)
            val lockedApps = prefs.getStringSet("LOCKED_APPS", null)

            if (savedPattern.isNullOrEmpty()) {
                Toast.makeText(requireContext(), "Vui lòng cài đặt mật khẩu trước khi bật!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (lockedApps.isNullOrEmpty()) {
                Toast.makeText(requireContext(), "Vui lòng chọn ít nhất 1 ứng dụng để khóa!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            (requireActivity() as? com.app.testservice.MainActivity)?.startLockService()
            binding.root.postDelayed({ updateUIState() }, 500)
        }

        binding.btnStopLockService.setOnClickListener {
            val intent = Intent(requireContext(), LockService::class.java).apply {
                action = LockService.Actions.STOP.toString()
            }
            requireContext().startService(intent)
            binding.root.postDelayed({ updateUIState() }, 500)
            Toast.makeText(requireContext(), "Đã tắt Lock Service", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        updateUIState()
    }

    private fun updateUIState() {
        val isLockRunning = LockService.isRunning

        binding.dotAppLock.visibility = if (isLockRunning) View.VISIBLE else View.GONE
        binding.btnStopLockService.isEnabled = isLockRunning
        binding.btnStartLockService.isEnabled = !isLockRunning

        binding.btnStartLockService.backgroundTintList = ColorStateList.valueOf(if (isLockRunning) Color.GRAY else Color.parseColor("#4CAF50"))
        binding.btnStopLockService.backgroundTintList = ColorStateList.valueOf(if (isLockRunning) Color.parseColor("#F44336") else Color.GRAY)
        binding.btnStartLockService.setTextColor(Color.WHITE)
        binding.btnStopLockService.setTextColor(Color.WHITE)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
