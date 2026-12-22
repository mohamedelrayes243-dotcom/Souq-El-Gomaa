
package com.souqelgomaa.app

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

object Session {

    var role by androidx.compose.runtime.mutableStateOf("customer")
        private set

    private var listener: com.google.firebase.firestore.ListenerRegistration? = null

    fun start() {
        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            role = "customer"
            listener?.remove()
            listener = null
            return
        }

        listener?.remove()

        listener = FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .addSnapshotListener { snapshot, _ ->
                role = snapshot?.getString("role") ?: "customer"
            }
    }

    fun setRole(value: String) {
        role = when (value.lowercase()) {
            "admin", "merchant", "customer" -> value.lowercase()
            else -> "customer"
        }
    }

    fun stop() {
        listener?.remove()
        listener = null
        role = "customer"
    }
}
