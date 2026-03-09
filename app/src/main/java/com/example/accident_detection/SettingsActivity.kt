package com.example.accident_detection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.accident_detection.databinding.ActivitySettingsBinding
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase

/**
 * Settings Screen: Professional Light Theme (Green, Silver, White).
 * Handles Profile management, Permissions visibility, and Logout.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupClickListeners()
        updatePermissionStatus()

        // Display current user email
        val user = Firebase.auth.currentUser
        binding.tvUserEmail.text = user?.email ?: "Guest User"
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbarSettings)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbarSettings.setNavigationOnClickListener {
            finish()
        }
    }

    private fun updatePermissionStatus() {
        val locationGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val smsGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        val phoneGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

        binding.tvStatusLocation.text = if (locationGranted) "GRANTED" else "DENIED"
        binding.tvStatusLocation.setTextColor(ContextCompat.getColor(this, if (locationGranted) R.color.safety_high else R.color.error_red))

        binding.tvStatusSms.text = if (smsGranted) "GRANTED" else "DENIED"
        binding.tvStatusSms.setTextColor(ContextCompat.getColor(this, if (smsGranted) R.color.safety_high else R.color.error_red))

        binding.tvStatusPhone.text = if (phoneGranted) "GRANTED" else "DENIED"
        binding.tvStatusPhone.setTextColor(ContextCompat.getColor(this, if (phoneGranted) R.color.safety_high else R.color.error_red))
    }

    private fun setupClickListeners() {
        binding.btnAddContact.setOnClickListener {
            startActivity(Intent(this, EmergencyContactActivity::class.java))
        }

        binding.btnLogout.setOnClickListener {
            Firebase.auth.signOut()
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
    }
}
