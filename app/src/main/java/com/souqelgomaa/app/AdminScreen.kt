@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Calendar

const val ADMIN_ID = "yhYwjrlNYQWkO4nFvbBmhHS0E1u1"
fun staffApp(): FirebaseApp {
    val ctx = FirebaseApp.getInstance().applicationContext
    return FirebaseApp.getApps(ctx).find { it.name == "staff" }
        ?: FirebaseApp.initializeApp(ctx, FirebaseApp.getInstance().options, "staff")
}

// عدد المواقف المستنية المدير (بيشتغل بعد دخول المدير)
@Composable
fun adminPending(): Int {
    val app = remember { staffApp() }
    var uid by remember { mutableStateOf(FirebaseAuth.getInstance(app).currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        FirebaseAuth.getInstance(app).addAuthStateListener(l)
        onDispose { FirebaseAuth.getInstance(app).removeAuthStateListener(l) }
    }
    var counts by remember { mutableStateOf(mapOf<String, Int>()) }
    DisposableEffect(uid) {
        val l = if (uid != ADMIN_ID) emptyList() else listOf("orders", "requests", "couriers").map { n ->
            FirebaseFirestore.getInstance(app).collection(n).whereEqualTo("status", "pending")
                .addSnapshotListener { s, _ -> if (s != null) counts = counts + (n to s.size()) }
        }
        onDispose { l.forEach { it.remove() } }
    }
    return if (uid == ADMIN_ID) counts.values.sum() else 0
}

@Composable
fun unread(collection: String): Int {
    val uid = auth.currentUser?.uid
    var n by remember { mutableStateOf(0) }
    DisposableEffect(uid) {
        val l = if (uid == null) null else db.collection(collection).whereEqualTo("userId", uid)
            .addSnapshotListener { s, _ -> if (s != null) n = s.documents.count { it.getBoolean("read") != true } }
        onDispose { l?.remove() }
    }
    return n
}

@Composable
fun Proof(data: String) {
    if (!data.startsWith("data:image")) return
    val image = remember(data) {
        val b = Base64.decode(data.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
    }
    image?.let { Image(it, "صورة التحويل", Modifier.fillMaxWidth().height(260.dp)) }
}

@Composable
fun AdminExtra() {
    val c = LocalContext.current
    val app = remember { staffApp() }
    if (FirebaseAuth.getInstance(app).currentUser?.uid != ADMIN_ID) {
        Text("ادخل الأول من «المناديب» بحساب المدير، وبعدين ارجع هنا", Modifier.padding(24.dp)); return
    }
    val store = remember { FirebaseFirestore.getInstance(app) }
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var customers by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val a = store.collection("orders").addSnapshotListener { s, _ -> if (s != null) orders = s.documents.sortedByDescending { it.text("code") } }
        val b = store.collection("customers").addSnapshotListener { s, _ -> if (s != null) customers = s.documents }
        onDispose { a.remove(); b.remove() }
    }
    var tab by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var remove by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    fun send(kind: String, to: String, t: String, b: String) = store.collection(kind).add(mapOf("userId" to to, "title" to t,
        "body" to b, "read" to false, "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("الطلبات", "رسائل وإشعارات", "العملاء", "رسم الشهر").forEachIndexed { i, t ->
                FilterChip(tab == i, { tab = i }, { Text(t) }, Modifier.padding(4.dp))
            }
        }
        LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                0 -> items(orders, key = { it.id }) { o ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${o.text("code")} — ${o.text("total")} ج.م — ${o.text("pay")}")
                            Text("${o.text("name")} | ${o.text("phone")}\n${o.text("city")} - ${o.text("address")}")
                            if (o.text("landmark").startsWith("http")) TextButton({ c.view(o.text("landmark")) }) { Text("📍 موقع العميل") }
                            Proof(o.text("transferRef"))
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("preparing" to "تجهيز", "shipped" to "للتوصيل", "delivered" to "تسليم", "cancelled" to "إلغاء").forEach { (st, label) ->
                                    FilterChip(o.text("status") == st, {
                                        o.reference.update("status", st).addOnSuccessListener {
                                            send("notifications", o.text("userId"), "تحديث طلبك", "طلبك ${o.text("code")}: $label")
                                            if (o.text("courierId").isNotEmpty()) send("notifications", o.text("courierId"),
                                                "المدير حدّث أوردرك", "${o.text("code")}: $label — ${o.text("name")} ${o.text("phone")}")
                                        }.addOnFailureListener(::fail)
                                    }, { Text(label) }, Modifier.padding(2.dp))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Field(title, "العنوان") { title = it }
                        Field(body, "النص") { body = it }
                        Text("المستلم: " + (customers.find { it.id == target }?.text("name") ?: "كل العملاء"))
                        listOf("messages" to "إرسال رسالة", "notifications" to "إرسال إشعار").forEach { (kind, label) ->
                            Big(label) {
                                if (title.isBlank() || body.isBlank()) c.toast("اكتب العنوان والنص")
                                else {
                                    (if (target.isEmpty()) customers.map { it.id } else listOf(target)).forEach { send(kind, it, title, body) }
                                    c.toast("اتبعت"); title = ""; body = ""
                                }
                            }
                        }
                        TextButton({ target = "" }) { Text("✅ اختيار الجميع") }
                    }
                    items(customers, key = { it.id }) { u ->
                        TextButton({ target = u.id }) { Text((if (target == u.id) "● " else "○ ") + u.text("name") + " " + u.text("phone")) }
                    }
                }
                2 -> items(customers, key = { "c" + it.id }) { u ->
                    ListItem(headlineContent = { Text(u.text("name")) }, supportingContent = { Text("${u.text("email")} ${u.text("phone")}") },
                        trailingContent = {
                            TextButton({
                                if (remove == u.id) u.reference.delete().addOnFailureListener(::fail) else remove = u.id
                            }) { Text(if (remove == u.id) "تأكيد المسح" else "🗑️") }
                        })
                }
                3 -> item {
                    val now = Calendar.getInstance()
                    val days = DoubleArray(now.get(Calendar.DAY_OF_MONTH))
                    orders.filter { it.text("status") != "cancelled" }.forEach { o ->
                        val d = o.getTimestamp("createdAt")?.toDate() ?: return@forEach
                        val cal = Calendar.getInstance().apply { time = d }
                        if (cal.get(Calendar.MONTH) == now.get(Calendar.MONTH) && cal.get(Calendar.YEAR) == now.get(Calendar.YEAR))
                            days[cal.get(Calendar.DAY_OF_MONTH) - 1] += o.num("total")
                    }
                    val max = maxOf(days.maxOrNull() ?: 0.0, 1.0)
                    Text("مبيعات شهر ${now.get(Calendar.MONTH) + 1}: ${days.sum()} ج.م", fontSize = 18.sp)
                    Row(Modifier.fillMaxWidth().height(160.dp), verticalAlignment = Alignment.Bottom) {
                        days.forEach { v ->
                            Box(Modifier.weight(1f).padding(horizontal = 1.dp).height((150 * v / max + 2).dp).background(Green))
                        }
                    }
                }
            }
        }
    }
}
