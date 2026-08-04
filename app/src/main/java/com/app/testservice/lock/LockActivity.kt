package com.app.testservice.lock

import android.app.Activity
import android.os.Bundle
import androidx.core.app.ActivityCompat
import com.app.testservice.databinding.ActivityLockBinding

class LockActivity: Activity() {
    private lateinit var binding: ActivityLockBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLockBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }
}