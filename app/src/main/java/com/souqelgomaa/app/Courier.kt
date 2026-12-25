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

private fun at(o: DocumentSnapshot) = o.getTimestamp("createdAt")?.toDate()?.time ?: Long.MAX_VALUE

@Composable
private fun OrderCard(o: DocumentSnapshot, actions: @Composable RowScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("${o.text("code")} — ${o.text("total")} ج.م")
            Text("🕒 ${orderDate(o)}")
            Text("العميل: ${o.text("name")} | ${o.text("phone")}")
            Text("${o.text("city")} - ${o.text("address")}")
            Pickups(o)
            Text(if (o.text("pay") in listOf("إنستاباي", "فودافون كاش / محفظة")) "📲 ${o.text("pay")} — اتأكد من المدير، متحصّلش نقدي" else "💵 حصّل ${o.text("total")} ج.م")
            val c = LocalContext.current
            if (o.text("landmark").startsWith("http")) TextButton({ c.view(o.text("landmark")) }) { Text("📍 موقع العميل على الخريطة") }
            Row(content = actions)
        }
    }
}

@Composable
fun CourierScreen() {
    val c = LocalContext.current
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val id = uid
    if (id == null) { CourierLogin { uid = auth.currentUser?.uid }; return }
    var me by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var f by remember { mutableStateOf(List(3) { "" }) }
    DisposableEffect(id) {
        val l = db.collection("couriers").document(id).addSnapshotListener { s, _ -> me = s }
        onDispose { l.remove() }
    }
    fun fail(e: Exception) = c.toast("تعذر التنفيذ: ${e.message}")
    val doc = me ?: return
    if (!doc.exists()) {
        CourierLogin { uid = auth.currentUser?.uid }
        return
    }
    if (doc.text("status") != "approved") {
        Text(if (doc.text("status") == "rejected") "طلبك اترفض" else "طلبك مستني موافقة المدير", Modifier.padding(24.dp))
        return
    }
    var open by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var mine by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(id) {
        val a = db.collection("orders").whereEqualTo("courierId", "")
            .addSnapshotListener { s, _ -> if (s != null) open = s.documents }
        val b = db.collection("orders").whereEqualTo("courierId", id).addSnapshotListener { s, _ -> if (s != null) mine = s.documents }
        onDispose { a.remove(); b.remove() }
    }
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("أوردرات متاحة") }
        // كل مندوب يشوف طلبات منطقته بس
        val areas = (doc.get("areas") as? List<*>).orEmpty()
        if (areas.isEmpty()) item { Text("⚠️ المدير لسه ما حددش منطقتك") }
        items(open.filter { it.text("status") in OPEN && it.text("area") in areas }.sortedByDescending { at(it) }, key = { it.id }) { o ->
            OrderCard(o) {
                TextButton({
                    o.reference.update("courierId", id, "courierName", doc.text("name"), "courierPhone", doc.text("phone"))
                        .addOnSuccessListener {
                            val who = "المندوب ${doc.text("name")} (${doc.text("phone")}) استلم الطلب ${o.text("code")}"
                            (listOf(o.text("userId"), ADMIN_ID) + (o.get("merchantIds") as? List<*>).orEmpty().map { "$it" })
                                .forEach { notifyUser(it, "🛵 مندوب للأوردر", who) }
                        }.addOnFailureListener(::fail)
                }) { Text("استلام الأوردر") }
            }
        }
        item { Text("أوردراتي") }
        item {
            val status = mapOf("pending" to "مستني", "confirmed" to "مؤكد", "preparing" to "بيتجهز", "ready" to "جاهز",
                "shipped" to "في الطريق", "delivered" to "اتسلم", "failed" to "فشل التسليم", "cancelled" to "ملغي", "returned" to "مرتجع")
            fun cell(t: String): @Composable () -> Unit = { Text(t) }
            Table(listOf("التاريخ" to 170.dp, "الطلب" to 170.dp, "العميل" to 100.dp, "المنطقة" to 110.dp,
                "المبلغ" to 80.dp, "الحالة" to 90.dp),
                mine.sortedByDescending { at(it) }.map<DocumentSnapshot, List<@Composable () -> Unit>> { o ->
                    listOf(cell(orderDate(o)), cell(o.text("code")), cell(o.text("name")), cell(o.text("area")),
                        cell(o.text("total")), cell(status[o.text("status")] ?: o.text("status")))
                })
        }
        items(mine.sortedByDescending { at(it) }, key = { "m" + it.id }) { o ->
            OrderCard(o) {
                val status = o.text("status")
                fun move(next: String, title: String) {
                    o.reference.update("status", next).addOnSuccessListener {
                        val merchants = (o.get("merchantIds") as? List<*>).orEmpty().map { "$it" }
                        notifyUser(o.text("userId"), title, o.text("code") + if (next == "delivered") " — قيّم الطلب من «طلباتي»" else "")
                        if (next != "shipped") (merchants + ADMIN_ID).forEach { notifyUser(it, title, "الأوردر ${o.text("code")}") }
                    }.addOnFailureListener(::fail)
                }
                val noMerchant = (o.get("merchantIds") as? List<*>).isNullOrEmpty()
                when {
                    status == "delivered" -> Text("✅ تم التسليم")
                    status == "cancelled" -> Text("ملغي")
                    status == "returned" -> Text("↩️ مرتجع")
                    status == "failed" -> Text("❌ تعذر التسليم")
                    status == "shipped" -> {
                        TextButton({ move("delivered", "✅ تم التسليم") }) { Text("✅ تم التسليم") }
                        TextButton({ move("failed", "❌ تعذر التسليم") }) { Text("تعذر التسليم") }
                    }
                    status == "ready" || noMerchant -> TextButton({ move("shipped", "🚚 طلبك في الطريق") }) { Text("استلمته وفي الطريق") }
                    else -> Text("⏳ مستني التاجر يجهزه")
                }
            }
        }
    }
}

@Composable
fun CourierAdmin() {
    val c = LocalContext.current
    val app = remember {
        val ctx = FirebaseApp.getInstance().applicationContext
        staffApp()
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