package com.app.testservice.lock

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.app.testservice.databinding.ActivitySetupPatternBinding

class SetupPatternActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySetupPatternBinding

    private var firstPattern = ""
    private var isConfirming = false

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetupPatternBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.patternLockView.onPatternComplete = { pattern ->
            if (pattern.length < 4) {
                binding.tvInstruction.text = "Mật khẩu phải nối ít nhất 4 điểm. Thử lại."
                binding.patternLockView.setErrorState()
                Handler(Looper.getMainLooper()).postDelayed({
                    binding.patternLockView.resetPattern()
                    binding.tvInstruction.text =
                        if (isConfirming) "Xác nhận lại mật khẩu" else "Vẽ mật khẩu mới"
                }, 1000)
            } else {
                if (!isConfirming) {
                    firstPattern = pattern
                    isConfirming = true
                    binding.tvInstruction.text = "Xác nhận lại mật khẩu"
                    binding.patternLockView.resetPattern()
                    binding.btnReset.visibility = View.VISIBLE
                } else {
                    if (pattern == firstPattern) {
                        savePattern(pattern)
                        Toast.makeText(this, "Cài đặt mật khẩu thành công!", Toast.LENGTH_SHORT)
                            .show()
                        finish()
                    } else {
                        binding.tvInstruction.text = "Mật khẩu không khớp. Thử lại."
                        binding.patternLockView.setErrorState()
                        Handler(Looper.getMainLooper()).postDelayed({
                            binding.patternLockView.resetPattern()
                            binding.tvInstruction.text = "Xác nhận lại mật khẩu"
                        }, 1000)
                    }
                }
            }
        }

        binding.btnReset.setOnClickListener {
            isConfirming = false
            firstPattern = ""
            binding.tvInstruction.text = "Vẽ mật khẩu mới"
            binding.patternLockView.resetPattern()
            binding.btnReset.visibility = View.GONE
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun savePattern(pattern: String) {
        val sharedPrefs = getSharedPreferences("LockPrefs", MODE_PRIVATE)
        sharedPrefs.edit { putString("PATTERN_PASSWORD", pattern) }
    }
}
