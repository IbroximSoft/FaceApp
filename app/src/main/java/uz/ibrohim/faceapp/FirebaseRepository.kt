package uz.ibrohim.faceapp

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import java.io.ByteArrayOutputStream
import java.util.*

class FirebaseRepository {

    private val firestore = FirebaseFirestore.getInstance()

    fun getUserData(onDataReceived: (String, String) -> Unit) {
        // Firebase-dan foydalanuvchi ma'lumotlarini olish
        val userRef = firestore.collection("users").document("userId") // Foydalanuvchi ID sini o'zgartirish
        userRef.get()
            .addOnSuccessListener { document ->
                if (document != null) {
                    val name = document.getString("name") ?: ""
                    val surname = document.getString("surname") ?: ""
                    onDataReceived(name, surname)
                }
            }
            .addOnFailureListener {
                // Xatolik yuz berdi
            }
    }

    fun getAllUsers(callback: (List<User>) -> Unit) {
        firestore.collection("users").get()
            .addOnSuccessListener { snapshot ->
                val users = snapshot.documents.mapNotNull {
                    val name = it.getString("name") ?: return@mapNotNull null
                    val surname = it.getString("surname") ?: return@mapNotNull null
                    val embedding = it.get("embedding") as? List<Double> ?: return@mapNotNull null
                    User(name, surname, embedding.map { d -> d.toFloat() }.toFloatArray())
                }
                callback(users)
            }
            .addOnFailureListener {
                callback(emptyList())
            }
    }

    fun uploadEmbeddingData(name: String, surname: String, embedding: FloatArray, callback: (Boolean) -> Unit) {
        // Check if user already exists
        val fullName = "${name.lowercase()}_${surname.lowercase()}"
        
        firestore.collection("users")
            .whereEqualTo("name", name)
            .whereEqualTo("surname", surname)
            .get()
            .addOnSuccessListener { documents ->
                if (documents.isEmpty) {
                    // User doesn't exist, create new
                    val data = hashMapOf(
                        "name" to name,
                        "surname" to surname,
                        "embedding" to embedding.toList(),
                        "id" to fullName,
                        "timestamp" to System.currentTimeMillis()
                    )
                    
                    firestore.collection("users")
                        .document(fullName)
                        .set(data)
                        .addOnSuccessListener { callback(true) }
                        .addOnFailureListener {
                            Log.e("FirebaseRepo", "Upload failed", it)
                            callback(false)
                        }
                } else {
                    Log.w("FirebaseRepo", "User already exists: $name $surname")
                    callback(false) // User already exists
                }
            }
            .addOnFailureListener {
                Log.e("FirebaseRepo", "Query failed", it)
                callback(false)
            }
    }
}