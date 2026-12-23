@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.media.RingtoneManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private val OPEN = listOf("pending", "confirmed", "preparing", "ready")

@Composable
private fun OrderCard(o: DocumentSnapshot, actions: @Composable RowScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("${o.text("code")} — ${o.text("total")} ج.م")
            Text("العميل: ${o.text("name")} | ${o.text("phone")}")
            Text("${o.text("city")} - ${o.text("address")}")
            val c = LocalContext.current
            if (o.text("landmark").startsWith("http")) TextButton({ c.view(o.text("landmark")) }) { Text("📍 موقع العميل على الخريطة") }
            Row(content = actions)
        }
    }
}

@Composable
fun CourierScreen() {
    val c = LocalContext.current
    val uid = auth.currentUser?.uid
    if (uid == null) { Text("سجّل دخول من «حسابي» الأول", Modifier.padding(24.dp)); return }
    var me by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var f by remember { mutableStateOf(List(3) { "" }) }
    DisposableEffect(uid) {
        val l = db.collection("couriers").document(uid).addSnapshotListener { s, _ -> me = s }
        onDispose { l.remove() }
    }
    fun fail(e: Exception) = c.toast("تعذر التنفيذ: ${e.message}")
    val doc = me ?: return
    if (!doc.exists()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🛵 التقديم كمندوب")
            listOf("الاسم", "العنوان", "رقم التليفون").forEachIndexed { i, l ->
                Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
            }
            Big("إرسال الطلب للمدير") {
                if (f[0].length < 2 || f[1].length < 5 || f[2].length < 8) c.toast("كمّل البيانات")
                else db.collection("couriers").document(uid).set(mapOf("name" to f[0], "address" to f[1], "phone" to f[2],
                    "status" to "pending", "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
            }
        }
        return
    }
    if (doc.text("status") != "approved") {
        Text(if (doc.text("status") == "rejected") "طلبك اترفض" else "طلبك مستني موافقة المدير", Modifier.padding(24.dp))
        return
    }
    var open by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var mine by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(uid) {
        var first = true
        val a = db.collection("orders").whereIn("status", OPEN).addSnapshotListener { s, _ ->
            if (s == null) return@addSnapshotListener
            if (!first && s.documentChanges.any { it.type == com.google.firebase.firestore.DocumentChange.Type.ADDED }) {
                RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
                c.toast("🔔 فيه أوردر جديد")
            }
            first = false
            open = s.documents
        }
        val b = db.collection("orders").whereEqualTo("courierId", uid).addSnapshotListener { s, _ -> if (s != null) mine = s.documents }
        onDispose { a.remove(); b.remove() }
    }
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("أوردرات متاحة") }
        items(open.filter { it.text("courierId").isEmpty() }, key = { it.id }) { o ->
            OrderCard(o) {
                val claim = o.text("claimId")
                if (claim.isEmpty()) TextButton({
                    o.reference.update(mapOf("claimId" to uid, "claimName" to doc.text("name"), "claimPhone" to doc.text("phone")))
                        .addOnFailureListener(::fail)
                }) { Text("طلب استلام الأوردر") }
                else Text(if (claim == uid) "مستني موافقة المدير" else "مندوب تاني طلبه")
            }
        }
        item { Text("أوردراتي") }
        items(mine, key = { "m" + it.id }) { o ->
            OrderCard(o) {
                if (o.text("status") != "delivered") {
                    TextButton({ o.reference.update("status", "shipped").addOnFailureListener(::fail) }) { Text("خرجت للتوصيل") }
                    TextButton({ o.reference.update("status", "delivered").addOnFailureListener(::fail) }) { Text("تم التسليم") }
                } else Text("✅ تم التسليم")
            }
        }
    }
}

@Composable
fun CourierAdmin() {
    val c = LocalContext.current
    val app = remember {
        val ctx = FirebaseApp.getInstance().applicationContext
        FirebaseApp.getApps(ctx).find { it.name == "staff" }
            ?: FirebaseApp.initializeApp(ctx, FirebaseApp.getInstance().options, "staff")
    }
    val staff = remember { FirebaseAuth.getInstance(app) }
    val store = remember { FirebaseFirestore.getInstance(app) }
    var ok by remember { mutableStateOf(staff.currentUser?.uid == "yhYwjrlNYQWkO4nFvbBmhHS0E1u1") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    if (!ok) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🔐 دخول المدير")
            Field(email, "البريد الإلكتروني") { email = it }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") },
                visualTransformation = PasswordVisualTransformation())
            Big("دخول") {
                if (email.isNotBlank() && pass.isNotBlank()) staff.signInWithEmailAndPassword(email.trim(), pass).addOnCompleteListener {
                    ok = staff.currentUser?.uid == "yhYwjrlNYQWkO4nFvbBmhHS0E1u1"
                    if (!ok) { staff.signOut(); c.toast("بيانات المدير غلط") }
                }
            }
        }
        return
    }
    var couriers by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val a = store.collection("couriers").addSnapshotListener { s, _ -> if (s != null) couriers = s.documents }
        val b = store.collection("orders").whereIn("status", OPEN).addSnapshotListener { s, _ -> if (s != null) orders = s.documents }
        onDispose { a.remove(); b.remove() }
    }
    fun fail(e: Exception) = c.toast("تعذر الحفظ: ${e.message}")
    fun notice(to: String, body: String) = store.collection("notifications").add(mapOf("userId" to to, "title" to "سوق الجمعة",
        "body" to body, "read" to false, "createdAt" to FieldValue.serverTimestamp()))
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("طلبات استلام الأوردرات") }
        items(orders.filter { it.text("claimId").isNotEmpty() && it.text("courierId").isEmpty() }, key = { it.id }) { o ->
            OrderCard(o) {
                Text(o.text("claimName"))
                TextButton({
                    val id = o.text("claimId")
                    o.reference.update(mapOf("courierId" to id, "courierName" to o.text("claimName"),
                        "courierPhone" to o.text("claimPhone"), "status" to "confirmed")).addOnSuccessListener {
                        notice(id, "استلمت الأوردر ${o.text("code")}")
                        notice(o.text("userId"), "المندوب ${o.text("claimName")} (${o.text("claimPhone")}) هيوصل طلبك")
                    }.addOnFailureListener(::fail)
                }) { Text("موافقة") }
                TextButton({ o.reference.update("claimId", "").addOnFailureListener(::fail) }) { Text("رفض") }
            }
        }
        item { Text("المناديب") }
        items(couriers, key = { "c" + it.id }) { m ->
            ListItem(headlineContent = { Text("${m.text("name")} — ${m.text("phone")}") },
                supportingContent = { Text("${m.text("address")} | ${m.text("status")}") },
                trailingContent = {
                    Row {
                        TextButton({ m.reference.update("status", "approved").addOnFailureListener(::fail) }) { Text("قبول") }
                        TextButton({ m.reference.update("status", "rejected").addOnFailureListener(::fail) }) { Text("رفض") }
                        TextButton({ m.reference.delete().addOnFailureListener(::fail) }) { Text("🗑️") }
                    }
                })
        }
    }
}