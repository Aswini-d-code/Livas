package com.example.accident_detection

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

import com.example.accident_detection.databinding.ActivityEmergencyContactsBinding
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class EmergencyContactActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmergencyContactsBinding
    private val db = Firebase.firestore
    private val auth = Firebase.auth
    private val TAG = "EmergencyContact"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEmergencyContactsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Offline-friendly loading
        loadContactsFromFirestore()

        binding.btnSaveContacts.setOnClickListener {
            saveContactsToFirestore()
        }
    }

    private fun loadContactsFromFirestore() {
        val currentUser = auth.currentUser ?: return

        // Firestore's cache will handle this if the user is offline
        db.collection("users").document(currentUser.uid)
            .get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    val contacts = document.get("emergencyContacts") as? List<Map<String, String>>
                    if (!contacts.isNullOrEmpty()) {
                        // Populate Primary
                        val primary = contacts[0]
                        binding.etContactName1.setText(primary["name"])
                        binding.etContactPhone1.setText(primary["phone"])

                        // Populate Secondary
                        if (contacts.size > 1) {
                            val secondary = contacts[1]
                            binding.etContactName2.setText(secondary["name"])
                            binding.etContactPhone2.setText(secondary["phone"])
                        }
                    }
                }
            }
    }

    private fun saveContactsToFirestore() {
        val name1 = binding.etContactName1.text.toString().trim()
        val phone1Raw = binding.etContactPhone1.text.toString().trim()
        val name2 = binding.etContactName2.text.toString().trim()
        val phone2Raw = binding.etContactPhone2.text.toString().trim()

        if (name1.isEmpty() || phone1Raw.isEmpty()) {
            Toast.makeText(this, "Primary contact required.", Toast.LENGTH_SHORT).show()
            return
        }

        val currentUser = auth.currentUser ?: return
        val contactsList = mutableListOf<Map<String, String>>()

        // Primary
        contactsList.add(mapOf("name" to name1, "phone" to formatPhoneNumber(phone1Raw)))

        // Secondary
        if (name2.isNotEmpty() && phone2Raw.isNotEmpty()) {
            contactsList.add(mapOf("name" to name2, "phone" to formatPhoneNumber(phone2Raw)))
        }

        val data = mapOf("emergencyContacts" to contactsList)

        // CRITICAL CHANGE: Use Set with Merge instead of Update
        // This prevents "Document Not Found" errors for new users
        db.collection("users").document(currentUser.uid)
            .set(data, SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(this, "Contacts saved!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun formatPhoneNumber(phone: String): String {
        val cleaned = phone.replace(Regex("[^0-9+]"), "")
        return when {
            cleaned.startsWith("+91") && cleaned.length == 13 -> cleaned
            cleaned.length == 10 -> "+91$cleaned"
            else -> cleaned
        }
    }
}