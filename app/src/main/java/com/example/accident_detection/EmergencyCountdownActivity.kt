package com.example.accident_detection

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.example.accident_detection.databinding.ActivityEmergencyCountdownBinding

class EmergencyCountdownActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmergencyCountdownBinding
    private var timer: CountDownTimer? = null

    companion object {
        private const val COUNTDOWN_SECONDS = 30
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeScreenAndBypassLock()
        binding = ActivityEmergencyCountdownBinding.inflate(layoutInflater)
        setContentView(binding.root)

        startTimer()

        binding.btnSafe.setOnClickListener {
            val intent = Intent(this, LocationService::class.java).apply {
                action = LocationService.ACTION_SAFE
            }
            startService(intent)
            timer?.cancel()
            finish()
        }

        binding.btnHelpNow.setOnClickListener {
            val intent = Intent(this, LocationService::class.java).apply {
                action = LocationService.ACTION_HELP_NOW
            }
            startService(intent)
            timer?.cancel()
            finish()
        }
    }

    private fun wakeScreenAndBypassLock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun startTimer() {
        binding.progressBar.max = COUNTDOWN_SECONDS
        timer = object : CountDownTimer(COUNTDOWN_SECONDS * 1000L, 1000) {
            override fun onTick(ms: Long) {
                val sec = (ms / 1000).toInt()
                binding.tvTimer.text = sec.toString()
                binding.progressBar.progress = sec
            }
            override fun onFinish() {
                // Service handles automatic trigger on finish
                finish()
            }
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
    }
}
