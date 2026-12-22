
package com.souqelgomaa.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

object Session {

    var role by mutableStateOf("customer")
        private set

    private var listener: ListenerRegistration? = null

    fun start() {
        listener?.remove()
        listener = null

        val user = FirebaseAuth.getInstance().currentUser

        if (user == null) {
            role = "customer"
            return
        }

        listener = FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .addSnapshotListener { snapshot, _ ->
                role = snapshot?.getString("role") ?: "customer"
            }
    }

    fun updateRole(value: String) {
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
