package com.example.accident_detection

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

/**
 * Splash Screen: Initializes the app and checks for existing sessions.
 * Essential for Offline reliability (Firebase local persistence).
 */
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure this layout uses @color/primary_light_green or white background
        setContentView(R.layout.android_splash)

        // --- PRODUCTION LOGIC ---
        // We remove the manual signOut() so that users who have logged in 
        // once can use the app OFFLINE immediately.

        Handler(Looper.getMainLooper()).postDelayed({

            val currentUser = FirebaseAuth.getInstance().currentUser

            if (currentUser != null) {
                // User is already logged in (Cached locally by Firebase)
                // Proceed to check permissions or Main Screen
                val intent = Intent(this, PermissionsActivity::class.java)
                startActivity(intent)
            } else {
                // No session found, proceed to Login
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(intent)
            }

            // Finish so user cannot navigate back to the splash screen
            finish()
        }, 2000) // 2 seconds delay
    }
}