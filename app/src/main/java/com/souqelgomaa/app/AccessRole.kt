package com.souqelgomaa.app

import androidx.compose.runtime.*
import com.google.firebase.auth.FirebaseAuth

// admin أو customer. التاجر والمندوب عملاء برضو، وليهم زرار إضافي
var userRole by mutableStateOf("customer")
var isMerchant by mutableStateOf(false)
var isCourier by mutableStateOf(false)
var isSupport by mutableStateOf(false)

@Composable
fun WatchRole() {
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    DisposableEffect(uid) {
        userRole = if (uid == ADMIN_ID) "admin" else "customer"
        isMerchant = false
        business = ""
        isCourier = false
        isSupport = false
        val id = uid
        val listeners = if (id == null || id == ADMIN_ID) emptyList() else listOf(
            db.collection("couriers").document(id).addSnapshotListener { s, _ -> isCourier = s?.getString("status") == "approved" },
            db.collection("support_agents").document(id).addSnapshotListener { s, _ -> isSupport = s?.getString("status") == "approved" },
            db.collection("staff").document(id).addSnapshotListener { s, _ ->
                isMerchant = s?.getString("role") == "merchant" && s.getString("status") == "approved"
                business = s?.getString("business").orEmpty()
            }
        )
        onDispose { listeners.forEach { it.remove() } }
    }
}