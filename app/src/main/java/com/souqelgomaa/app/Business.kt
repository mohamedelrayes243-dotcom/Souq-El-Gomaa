package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

@Composable
private fun watch(store: FirebaseFirestore, name: String): List<DocumentSnapshot> {
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(name) {
        val l = store.collection(name).addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    return list
}

// مبيعات متجر واحد داخل الأوردر
private fun share(o: DocumentSnapshot, id: String) = (o.get("items") as? List<*>).orEmpty()
    .filterIsInstance<Map<*, *>>().filter { it["merchantId"] == id }
    .sumOf { (it["price"].toString().toDoubleOrNull() ?: 0.0) * (it["qty"].toString().toDoubleOrNull() ?: 0.0) }

// أوردرات المتجر: استلام ثم تجهيز ثم جاهز للمندوب
@Composable
fun StoreOrders(uid: String) {
    val c = LocalContext.current
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(uid) {
        val l = db.collection("orders").whereArrayContains("merchantIds", uid)
            .addSnapshotListener { s, _ -> if (s != null) orders = s.documents.sortedByDescending { it.text("code") } }
        onDispose { l.remove() }
    }
    StoreLocation(uid)
    var q by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    fun tag(o: DocumentSnapshot) = "mo_${uid}_${o.id}"
    // الأوردر اللي التاجر خلص دوره فيه بس هو اللي ينفع يتخفي
    fun finished(o: DocumentSnapshot) = uid in (o.get("readyBy") as? List<*>).orEmpty() ||
        o.text("status") in listOf("ready", "shipped", "delivered", "cancelled", "failed", "returned")
    val hiddenCount = orders.count { tag(it) in Seen.hidden }
    SouqSearch(q, "ابحث برقم الأوردر أو المنتج") { q = it }
    Row {
        TextButton({ orders.filter { finished(it) }.forEach { Seen.hide(c, tag(it)) } }) { Text("🙈 إخفاء المنتهية") }
        if (hiddenCount > 0) TextButton({ showHidden = !showHidden }) {
            Text(if (showHidden) "رجوع للأوردرات" else "👁️ المخفية ($hiddenCount)")
        }
    }
    val shown = orders.filter { o ->
        (tag(o) in Seen.hidden) == (showHidden && hiddenCount > 0) && matches(q, o.text("code"),
            (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
                .filter { it["merchantId"] == uid }.joinToString(" ") { "${it["name"]}" })
    }
    if (shown.isEmpty()) Text("مفيش أوردرات هنا", Modifier.padding(16.dp))
    var picked by remember { mutableStateOf(setOf<String>()) }
    val waiting = shown.filter { it.text("status") == "pending" || it.text("status") == "confirmed" }
    val chosen = waiting.filter { it.id in picked }
    if (waiting.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(chosen.size == waiting.size, { on -> picked = if (on) waiting.map { it.id }.toSet() else emptySet() })
            Text("تحديد الكل", Modifier.weight(1f))
            TextButton(enabled = chosen.isNotEmpty(), onClick = {
                chosen.forEach { o -> merchantStep(o, uid, false) { c.toast(it) } }
                picked = emptySet()
            }) { Text("📥 قبول المحدد (${chosen.size})") }
        }
        Big("📥 قبول الكل (${waiting.size})") {
            waiting.forEach { o -> merchantStep(o, uid, false) { c.toast(it) } }
            picked = emptySet()
        }
    }
    shown.forEach { o ->
      key(o.id) {
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("${o.text("code")} — ${share(o, uid)} ج.م — ${ar(o.text("status"))}")
                Text("🕒 ${orderDate(o)}")
                (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
                    .filter { it["merchantId"] == uid }.forEach { Text("• ${it["name"]} × ${it["qty"]}") }
                val status = o.text("status")
                val iAmReady = uid in (o.get("readyBy") as? List<*>).orEmpty()
                if (status == "pending" || status == "confirmed")
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(o.id in picked, { on -> picked = if (on) picked + o.id else picked - o.id })
                        Text("تحديد")
                    }
                if (status == "pending" || status == "confirmed")
                    Big("📥 قبول الأوردر") { merchantStep(o, uid, false) { c.toast(it) } }
                else if (status == "preparing" && !iAmReady)
                    Big("✅ الأوردر جاهز للمندوب") { merchantStep(o, uid, true) { c.toast(it) } }
                if (tag(o) in Seen.hidden) TextButton({ Seen.unhide(c, tag(o)) }) { Text("↩️ إظهار") }
                else if (finished(o)) TextButton({ Seen.hide(c, tag(o)) }) { Text("🙈 إخفاء") }
            }
        }
      }
    }
}

// داشبورد وكشف حساب المدير
@Composable
fun Accounts() {
    val c = LocalContext.current
    val app = remember { staffApp() }
    if (com.google.firebase.auth.FirebaseAuth.getInstance(app).currentUser?.uid != ADMIN_ID) {
        Text("ادخل الأول من «المناديب» بحساب المدير", Modifier.padding(24.dp)); return
    }
    val store = remember { FirebaseFirestore.getInstance(app) }
    val orders = watch(store, "orders")
    val shops = watch(store, "staff").filter { it.text("role") == "merchant" && it.text("status") == "approved" }
    val rates = watch(store, "merchants").associate { it.id to it.num("commission") }
    val done = orders.filter { it.text("status") == "delivered" }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("📊 الداشبورد", fontSize = 22.sp)
            Text("كل الأوردرات: ${orders.size} | اتسلمت: ${done.size}")
            Text("المبيعات: ${"%.2f".format(done.sumOf { it.num("total") })} ج.م")
            Text("🧾 كشف حساب المتاجر", fontSize = 20.sp, modifier = Modifier.padding(top = 12.dp))
        }
        items(shops, key = { it.id }) { s ->
            val id = s.id
            val mine = done.filter { share(it, id) > 0 }
            val open = mine.filter { it.getBoolean("settled_$id") != true }
            val rate = rates[id] ?: 0.0
            val sales = open.sumOf { share(it, id) }
            val fee = sales * rate / 100
            var input by remember(rate) { mutableStateOf(rate.toString()) }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(s.text("name"), fontSize = 18.sp)
                    Field(input, "نسبة العمولة %") { input = it }
                    TextButton({
                        val v = input.toDoubleOrNull()
                        if (v == null || v < 0 || v > 100) c.toast("نسبة غير صحيحة")
                        else store.collection("merchants").document(id)
                            .set(mapOf("name" to s.text("name"), "commission" to v), SetOptions.merge())
                    }) { Text("💾 حفظ النسبة") }
                    Text("إجمالي المبيعات: ${"%.2f".format(mine.sumOf { share(it, id) })}")
                    Text("غير مسوّى: ${"%.2f".format(sales)} | العمولة: ${"%.2f".format(fee)} | للتاجر: ${"%.2f".format(sales - fee)}")
                    open.forEach { o -> Text("• ${o.text("code")}: ${share(o, id)} ج.م — عمولة ${"%.2f".format(share(o, id) * rate / 100)}") }
                    if (open.isNotEmpty()) ConfirmButton("✅ تسوية الحساب", "تأكيد إن التاجر استلم ${"%.2f".format(sales - fee)} ج.م؟") {
                        val b = store.batch()
                        open.take(400).forEach { b.update(it.reference, "settled_$id", true) }
                        b.set(store.collection("settlements").document(), mapOf("merchantId" to id,
                            "amount" to open.take(400).sumOf { share(it, id) } * (1 - rate / 100), "createdAt" to FieldValue.serverTimestamp()))
                        b.set(store.collection("notifications").document(), mapOf("userId" to id, "title" to "تسوية الحساب",
                            "body" to "تم استلام مبلغك المستحق", "read" to false, "createdAt" to FieldValue.serverTimestamp()))
                        b.commit().addOnFailureListener { c.toast("تعذر: ${it.message}") }
                    }
                }
            }
        }
    }
}