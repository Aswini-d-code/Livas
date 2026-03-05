package com.example.accident_detection

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity

import com.example.accident_detection.databinding.ActivitySettingsBinding
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase

/**
 * Settings Screen: Part of the Light Green / White theme.
 * Handles Profile management and Logout.
 */
class SettingsActivity : AppCompatActivity(), View.OnClickListener {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set the click listeners
        binding.btnEditContacts.setOnClickListener(this)
        binding.btnLogout.setOnClickListener(this)
        binding.btnBack.setOnClickListener(this)

        // Optional: Display current user email for a professional look
        val user = Firebase.auth.currentUser
        binding.tvUserEmail.text = user?.email ?: "Guest User"
    }

    override fun onClick(v: View?) {
        when (v?.id) {
            R.id.btnEditContacts -> {
                startActivity(Intent(this, EmergencyContactActivity::class.java))
            }
            R.id.btnLogout -> {
                // Sign out
                Firebase.auth.signOut()

                // Clear task stack so user cannot go "back" into the app after logout
                val intent = Intent(this, LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
            R.id.btnBack -> {
                // Returns to MainActivity
                finish()
            }
        }
    }
}