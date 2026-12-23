package com.souqelgomaa.app

import androidx.compose.runtime.*
import com.google.firebase.auth.FirebaseAuth

// loading / customer / merchant / courier / admin
var userRole by mutableStateOf("loading")

fun homeFor(role: String) = when (role) {
    "admin" -> "admin_panel"
    "merchant" -> "merchant"
    "courier" -> "courier"
    else -> "home"
}

@Composable
fun WatchRole() {
    val staffAuth = remember { FirebaseAuth.getInstance(staffApp()) }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    var manager by remember { mutableStateOf(staffAuth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val main = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        val other = FirebaseAuth.AuthStateListener { manager = it.currentUser?.uid }
        auth.addAuthStateListener(main)
        staffAuth.addAuthStateListener(other)
        onDispose { auth.removeAuthStateListener(main); staffAuth.removeAuthStateListener(other) }
    }
    DisposableEffect(uid, manager) {
        var courier: Boolean? = null
        var merchant: Boolean? = null
        fun update() {
            userRole = when {
                uid == ADMIN_ID || manager == ADMIN_ID -> "admin"
                uid == null -> "customer"
                courier == true -> "courier"
                merchant == true -> "merchant"
                courier == null || merchant == null -> "loading"
                else -> "customer"
            }
        }
        userRole = "loading"
        update()
        val id = uid
        val listeners = if (id == null) emptyList() else listOf(
            db.collection("couriers").document(id).addSnapshotListener { s, _ -> courier = s?.exists() == true; update() },
            db.collection("staff").document(id).addSnapshotListener { s, _ -> merchant = s?.getString("role") == "merchant"; update() }
        )
        onDispose { listeners.forEach { it.remove() } }
    }
}
