package com.app.testservice.shimeji

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.app.testservice.MainActivity
import com.app.testservice.R
import com.app.testservice.databinding.FragmentShimejiBinding
import com.app.testservice.service.ShimejiService

class ShimejiFragment : Fragment() {

    private var _binding: FragmentShimejiBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var characterAdapter: CharacterAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentShimejiBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Dùng một file SharedPreferences riêng cho UI để tránh bị tiến trình Service ngầm đè mất dữ liệu
        val prefs = requireContext().getSharedPreferences("ShimejiUIConfig", Context.MODE_PRIVATE)
        
        Log.d("Check prefs", "onViewCreated: ${prefs.all}")
        val savedSizeScale = prefs.getFloat("SIZE_SCALE", 1.0f)
        val savedSpeedScale = prefs.getFloat("SPEED_SCALE", 1.0f)
        Log.d("ShimejiPrefs", "Load Prefs: SIZE_SCALE=$savedSizeScale, SPEED_SCALE=$savedSpeedScale")
        
        binding.sbSize.progress = (savedSizeScale * 100).toInt()
        binding.sbSpeed.progress = (savedSpeedScale * 10).toInt()
        binding.tvSize.text = String.format("Kích thước: %.1fx", savedSizeScale)
        binding.tvSpeed.text = String.format("Tốc độ: %.1fx", savedSpeedScale)

        // Khởi tạo danh sách nhân vật
        val characters = listOf(
            ShimejiCharacter("dog", "Chó (Dog)", R.drawable.pet_sprite),
            ShimejiCharacter("cat", "Mèo (Cat)", R.drawable.cat_sprite)
        )
        
        characterAdapter = CharacterAdapter(characters) { selectedCharacter ->
            // Có thể xử lý khi chọn nhân vật (ví dụ: phát tiếng kêu, log...)
        }
        
        binding.rvCharacters.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCharacters.adapter = characterAdapter

        fun sendConfigBroadcast(forceCommit: Boolean = false) {
            val sizeScale = binding.sbSize.progress / 100f
            val speedScale = binding.sbSpeed.progress / 10f
            Log.d("ShimejiPrefs", "Save Prefs (commit=$forceCommit): SIZE_SCALE=$sizeScale, SPEED_SCALE=$speedScale")
            
            val editor = prefs.edit()
                .putFloat("SIZE_SCALE", sizeScale)
                .putFloat("SPEED_SCALE", speedScale)
                
            if (forceCommit) {
                editor.commit() // Ghi đồng bộ xuống bộ nhớ trong (disk) ngay lập tức
            } else {
                editor.apply()  // Ghi bất đồng bộ (tránh lag UI khi đang kéo)
            }
                
            val intent = Intent("com.app.testservice.UPDATE_SHIMEJI_CONFIG").apply {
                putExtra("EXTRA_SIZE_SCALE", sizeScale)
                putExtra("EXTRA_SPEED_SCALE", speedScale)
                setPackage(requireContext().packageName)
            }
            requireContext().sendBroadcast(intent)
        }

        binding.sbSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val scale = progress / 100f
                binding.tvSize.text = String.format("Kích thước: %.1fx", scale)
                if (fromUser) sendConfigBroadcast(forceCommit = false)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                sendConfigBroadcast(forceCommit = true)
            }
        })

        binding.sbSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val scale = progress / 10f
                binding.tvSpeed.text = String.format("Tốc độ: %.1fx", scale)
                if (fromUser) sendConfigBroadcast(forceCommit = false)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                sendConfigBroadcast(forceCommit = true)
            }
        })

        binding.btnSpawnPet.setOnClickListener {
            if ((requireActivity() as? com.app.testservice.MainActivity)?.checkOverlayPermission() == true) {
                val selectedCharacter = characterAdapter.getSelectedCharacter()
                val resId = selectedCharacter.resId
                val sizeScale = binding.sbSize.progress / 100f
                val speedScale = binding.sbSpeed.progress / 10f

                val intent = Intent(requireContext(), ShimejiService::class.java).apply {
                    action = ShimejiService.Actions.SPAWN_PET.toString()
                    putExtra("EXTRA_RES_ID", resId)
                    putExtra("EXTRA_SIZE_SCALE", sizeScale)
                    putExtra("EXTRA_SPEED_SCALE", speedScale)
                }
                
                val isRunning = (requireActivity() as? com.app.testservice.MainActivity)?.isShimejiServiceRunning() == true
                if (!isRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    requireContext().startForegroundService(intent)
                } else {
                    requireContext().startService(intent)
                }
                
                binding.root.postDelayed({ updateUIState() }, 500)
            }
        }

        binding.btnClearPets.setOnClickListener {
            val isRunning = (requireActivity() as? com.app.testservice.MainActivity)?.isShimejiServiceRunning() == true
            if (isRunning) {
                val intent = Intent(requireContext(), ShimejiService::class.java).apply {
                    action = ShimejiService.Actions.CLEAR_ALL.toString()
                }
                requireContext().startService(intent)
            } else {
//                Toast.makeText(requireContext(), "Service chưa bật", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnStartShimejiService.setOnClickListener {
            if ((requireActivity() as? MainActivity)?.checkOverlayPermission() == true) {
                val intent = Intent(requireContext(), ShimejiService::class.java).apply {
                    action = ShimejiService.Actions.START.toString()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    requireContext().startForegroundService(intent)
                } else {
                    requireContext().startService(intent)
                }
                
                binding.root.postDelayed({ updateUIState() }, 500)
//                Toast.makeText(requireContext(), "Đã bật Shimeji Service", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnStopShimejiService.setOnClickListener {
            val intent = Intent(requireContext(), ShimejiService::class.java).apply {
                action = ShimejiService.Actions.STOP.toString()
            }
            requireContext().startService(intent)
            
            binding.root.postDelayed({ updateUIState() }, 500)
//            Toast.makeText(requireContext(), "Đã tắt Shimeji Service", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        updateUIState()
    }

    private fun updateUIState() {
        val isShimejiRunning = (requireActivity() as? com.app.testservice.MainActivity)?.isShimejiServiceRunning() ?: false

        binding.dotShimeji.visibility = if (isShimejiRunning) View.VISIBLE else View.GONE
        binding.btnStopShimejiService.isEnabled = isShimejiRunning
        binding.btnSpawnPet.isEnabled = isShimejiRunning
        binding.btnClearPets.isEnabled = isShimejiRunning
        binding.btnStartShimejiService.isEnabled = !isShimejiRunning
        
        binding.btnStartShimejiService.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.GRAY else Color.parseColor("#4CAF50"))
        binding.btnStopShimejiService.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.parseColor("#F44336") else Color.GRAY)
        binding.btnSpawnPet.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.parseColor("#4CAF50") else Color.GRAY)
        binding.btnClearPets.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.parseColor("#4CAF50") else Color.GRAY)
        binding.btnStartShimejiService.setTextColor(Color.WHITE)
        binding.btnStopShimejiService.setTextColor(Color.WHITE)
        binding.btnSpawnPet.setTextColor(Color.WHITE)
        binding.btnClearPets.setTextColor(Color.WHITE)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
