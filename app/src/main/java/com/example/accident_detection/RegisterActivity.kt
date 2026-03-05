package com.example.accident_detection

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View // Correct import for Visibility
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
// REMOVED: import androidx.glance.visibility
import androidx.lifecycle.lifecycleScope
import com.example.accident_detection.databinding.ActivityRegisterBinding
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.launch

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private val auth = Firebase.auth
    private val db = Firebase.firestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val user = auth.currentUser
        if (user == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding.btnRegister.setOnClickListener {
            val name = binding.etName.text.toString().trim()
            if (name.isEmpty()) {
                binding.etName.setError("Please enter your name")
                return@setOnClickListener
            }
            registerUser(user.uid, name)
        }
    }

    private fun registerUser(userId: String, name: String) {
        binding.btnRegister.isEnabled = false

        // This will work now because we are using android.view.View
        // Ensure your activity_register.xml has a view with android:id="@+id/progressBar"
        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch {
            try {
                val userMap = mapOf("name" to name, "uid" to userId)
                db.collection("users").document(userId).set(userMap)

                navigateToMain()
            } catch (e: Exception) {
                Log.e("Register", "Error during registration", e)
                binding.btnRegister.isEnabled = true
                binding.progressBar.visibility = View.GONE
                Toast.makeText(this@RegisterActivity, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finishAffinity()
    }
}