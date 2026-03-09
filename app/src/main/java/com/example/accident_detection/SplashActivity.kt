package com.example.accident_detection

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.android_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            val prefs = getSharedPreferences("LivasPrefs", MODE_PRIVATE)
            val onboardingComplete = prefs.getBoolean("onboarding_complete", false)

            if (!onboardingComplete) {
                startActivity(Intent(this, OnboardingActivity::class.java))
            } else {
                val currentUser = FirebaseAuth.getInstance().currentUser
                if (currentUser != null) {
                    startActivity(Intent(this, MainActivity::class.java))
                } else {
                    startActivity(Intent(this, LoginActivity::class.java))
                }
            }
            finish()
        }, 2000)
    }
}
