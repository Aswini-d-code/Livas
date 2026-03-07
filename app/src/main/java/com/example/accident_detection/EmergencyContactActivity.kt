package com.example.accident_detection

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.accident_detection.databinding.ActivityEmergencyContactsBinding
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import org.json.JSONArray
import org.json.JSONObject

class EmergencyContactActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmergencyContactsBinding

    private val db = Firebase.firestore
    private val auth = Firebase.auth

    private val TAG = "EmergencyContact"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityEmergencyContactsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loadContactsFromFirestore()

        binding.btnSaveContacts.setOnClickListener {
            saveContactsToFirestore()
        }
    }

    /**
     * LOAD CONTACTS
     * First try Firebase
     * If fails -> load cached contacts
     */
    private fun loadContactsFromFirestore() {

        val currentUser = auth.currentUser ?: return

        db.collection("users")
            .document(currentUser.uid)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists()) {

                    val contacts =
                        document.get("emergencyContacts") as? List<Map<String, String>>

                    if (!contacts.isNullOrEmpty()) {

                        populateContacts(contacts)

                        // Save contacts locally for offline use
                        cacheContactsLocally(contacts)
                    }
                }
            }
            .addOnFailureListener {

                Log.e(TAG, "Firestore failed, loading cached contacts")

                loadCachedContacts()
            }
    }

    /**
     * POPULATE UI FIELDS
     */
    private fun populateContacts(contacts: List<Map<String, String>>) {

        val primary = contacts[0]

        binding.etContactName1.setText(primary["name"])
        binding.etContactPhone1.setText(primary["phone"])

        if (contacts.size > 1) {

            val secondary = contacts[1]

            binding.etContactName2.setText(secondary["name"])
            binding.etContactPhone2.setText(secondary["phone"])
        }
    }

    /**
     * SAVE CONTACTS
     */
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

        contactsList.add(
            mapOf(
                "name" to name1,
                "phone" to formatPhoneNumber(phone1Raw)
            )
        )

        if (name2.isNotEmpty() && phone2Raw.isNotEmpty()) {

            contactsList.add(
                mapOf(
                    "name" to name2,
                    "phone" to formatPhoneNumber(phone2Raw)
                )
            )
        }

        val data = mapOf(
            "emergencyContacts" to contactsList
        )

        db.collection("users")
            .document(currentUser.uid)
            .set(data, SetOptions.merge())
            .addOnSuccessListener {

                Toast.makeText(this, "Contacts saved!", Toast.LENGTH_SHORT).show()

                // Cache locally for offline
                cacheContactsLocally(contactsList)

                finish()
            }
            .addOnFailureListener { e ->

                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /**
     * CACHE CONTACTS LOCALLY
     */
    private fun cacheContactsLocally(contacts: List<Map<String, String>>) {

        val prefs = getSharedPreferences("OfflineData", Context.MODE_PRIVATE)

        val jsonArray = JSONArray()

        contacts.forEach {

            val obj = JSONObject()

            obj.put("name", it["name"])
            obj.put("phone", it["phone"])

            jsonArray.put(obj)
        }

        prefs.edit()
            .putString("cached_contacts", jsonArray.toString())
            .apply()
    }

    /**
     * LOAD CACHED CONTACTS (OFFLINE)
     */
    private fun loadCachedContacts() {

        val prefs = getSharedPreferences("OfflineData", Context.MODE_PRIVATE)

        val json = prefs.getString("cached_contacts", null)

        if (json == null) return

        val contacts = mutableListOf<Map<String, String>>()

        val jsonArray = JSONArray(json)

        for (i in 0 until jsonArray.length()) {

            val obj = jsonArray.getJSONObject(i)

            contacts.add(
                mapOf(
                    "name" to obj.getString("name"),
                    "phone" to obj.getString("phone")
                )
            )
        }

        populateContacts(contacts)
    }

    /**
     * FORMAT PHONE NUMBER
     */
    private fun formatPhoneNumber(phone: String): String {

        val cleaned = phone.replace(Regex("[^0-9+]"), "")

        return when {

            cleaned.startsWith("+91") && cleaned.length == 13 -> cleaned

            cleaned.length == 10 -> "+91$cleaned"

            else -> cleaned
        }
    }
}