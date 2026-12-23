@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.souqelgomaa.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private fun money(v: Double) = "%.2f".format(v)
private fun month(d: DocumentSnapshot) = d.getTimestamp("createdAt")?.toDate()
    ?.let { java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(it) }.orEmpty()
private fun items(o: DocumentSnapshot, id: String) = (o.get("items") as? List<*>).orEmpty()
    .filterIsInstance<Map<*, *>>().filter { it["merchantId"] == id }
private fun n(v: Any?) = v?.toString()?.toDoubleOrNull()

// المبيعات والعمولة لمتجر في أوردر واحد
private fun amounts(o: DocumentSnapshot, id: String, current: Double): Pair<Double, Double> {
    val base = n((o.get("rates") as? Map<*, *>)?.get(id)) ?: current
    var sales = 0.0
    var fee = 0.0
    items(o, id).forEach {
        val line = (n(it["price"]) ?: 0.0) * (n(it["qty"]) ?: 0.0)
        sales += line
        fee += line * (n(it["offerRate"]) ?: base) / 100
    }
    return sales to fee
}

@Composable
private fun MonthPicker(docs: List<DocumentSnapshot>, selected: String, pick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        (listOf("") + docs.map(::month).filter { it.isNotEmpty() }.distinct().sortedDescending()).forEach { m ->
            FilterChip(selected == m, { pick(m) }, { Text(m.ifEmpty { "الكل" }) }, Modifier.padding(2.dp))
        }
    }
}

@Composable
private fun StoreAccount(name: String, id: String, rate: Double, delivered: List<DocumentSnapshot>,
                         paid: List<DocumentSnapshot>, ads: List<DocumentSnapshot>, m: String) {
    fun inMonth(d: DocumentSnapshot) = m.isEmpty() || month(d) == m
    val mine = delivered.filter { items(it, id).isNotEmpty() }
    val myAds = ads.filter { it.text("merchantId") == id }
    val shown = mine.filter(::inMonth)
    val sales = shown.sumOf { amounts(it, id, rate).first }
    val fee = shown.sumOf { amounts(it, id, rate).second }
    val adFee = myAds.filter(::inMonth).sumOf { it.num("fee") }
    val allNet = mine.sumOf { amounts(it, id, rate).let { a -> a.first - a.second } } - myAds.sumOf { it.num("fee") }
    val payments = paid.filter { it.text("merchantId") == id }
    Text(name, fontSize = 18.sp)
    Text("المبيعات: ${money(sales)} ج.م")
    Text("العمولة: ${money(fee)} ج.م")
    if (adFee > 0) Text("رسوم العروض المدفوعة: ${money(adFee)} ج.م")
    Text("مستحقات الفترة: ${money(sales - fee - adFee)} ج.م")
    Text("المسدد (الكل): ${money(payments.sumOf { it.num("amount") })} ج.م")
    Text("المتبقي (الكل): ${money(allNet - payments.sumOf { it.num("amount") })} ج.م", fontSize = 18.sp)
    shown.forEach { o -> amounts(o, id, rate).let { Text("• ${o.text("code")}: ${money(it.first)} — عمولة ${money(it.second)}", fontSize = 12.sp) } }
    payments.filter(::inMonth).forEach { Text("💵 تم سداد ${money(it.num("amount"))} ج.م (${month(it)})", fontSize = 12.sp) }
}

@Composable
fun MerchantStatement(uid: String) {
    val orders = liveDocs("so$uid") { db.collection("orders").whereArrayContains("merchantIds", uid) }
    val paid = liveDocs("sp$uid") { db.collection("settlements").whereEqualTo("merchantId", uid) }
    val ads = liveDocs("sa$uid") { db.collection("ads").whereEqualTo("merchantId", uid) }
    val rates = liveDocs("sr$uid") { db.collection("merchants") }
    val rate = rates.find { it.id == uid }?.num("commission") ?: 0.0
    var m by remember { mutableStateOf("") }
    val delivered = orders.filter { it.text("status") == "delivered" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MonthPicker(delivered, m) { m = it }
        Text("نسبة العمولة: $rate%")
        StoreAccount("كشف حسابي", uid, rate, delivered, paid, ads, m)
    }
}

@Composable
fun AccountingAdmin(store: FirebaseFirestore) {
    val c = LocalContext.current
    val orders = liveDocs("ao") { store.collection("orders") }
    val staff = liveDocs("as") { store.collection("staff") }
    val rates = liveDocs("ar") { store.collection("merchants") }.associate { it.id to it.num("commission") }
    val paid = liveDocs("ap") { store.collection("settlements") }
    val ads = liveDocs("aa") { store.collection("ads") }
    val fees = liveDocs("af") { store.collection("settings") }.find { it.id == "fees" }
    val shops = staff.filter { it.text("role") == "merchant" && it.text("status") == "approved" }
    val delivered = orders.filter { it.text("status") == "delivered" }
    var m by remember { mutableStateOf("") }
    val shown = delivered.filter { m.isEmpty() || month(it) == m }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var delivery by remember(fees?.text("delivery")) { mutableStateOf(fees?.text("delivery").orEmpty()) }
        var wallet by remember(fees?.text("wallet")) { mutableStateOf(fees?.text("wallet").orEmpty()) }
        var insta by remember(fees?.text("instapay")) { mutableStateOf(fees?.text("instapay").orEmpty()) }
        Field(delivery, "رسوم التوصيل") { delivery = it }
        Field(wallet, "رقم المحفظة (فودافون كاش)") { wallet = it }
        Field(insta, "عنوان إنستا باي") { insta = it }
        Big("💾 حفظ الإعدادات") {
            val v = delivery.toDoubleOrNull()
            if (v == null || v < 0) c.toast("اكتب رسوم توصيل صحيحة")
            else store.collection("settings").document("fees")
                .set(mapOf("delivery" to v, "wallet" to wallet.trim(), "instapay" to insta.trim()))
                .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
        }
        MonthPicker(delivered, m) { m = it }
        val totals = shops.map { s -> shown.map { amounts(it, s.id, rates[s.id] ?: 0.0) } }.flatten()
        Text("📊 كشف تجميعي", fontSize = 20.sp)
        Text("إجمالي المبيعات: ${money(totals.sumOf { it.first })} ج.م")
        Text("إجمالي العمولات: ${money(totals.sumOf { it.second })} ج.م")
        Text("إجمالي رسوم التوصيل: ${money(shown.sumOf { it.num("deliveryFee") })} ج.م")
        HorizontalDivider()
        Text("🛵 رسوم التوصيل لكل مندوب", fontSize = 20.sp)
        shown.groupBy { it.text("courierName").ifEmpty { "بدون مندوب" } }.forEach { (name, list) ->
            Text("$name: ${list.size} أوردر — ${money(list.sumOf { it.num("deliveryFee") })} ج.م")
        }
        HorizontalDivider()
        Text("🧾 المتاجر", fontSize = 20.sp)
        shops.forEach { s ->
            val id = s.id
            val rate = rates[id] ?: 0.0
            var input by remember(id, rate) { mutableStateOf(rate.toString()) }
            var pay by remember(id) { mutableStateOf("") }
            StoreAccount(s.text("storeName").ifEmpty { s.text("name") }, id, rate, delivered, paid, ads, m)
            Field(input, "نسبة العمولة %") { input = it }
            TextButton({
                val v = input.toDoubleOrNull()
                if (v == null || v < 0 || v > 100) c.toast("نسبة غير صحيحة")
                else store.collection("merchants").document(id)
                    .set(mapOf("name" to s.text("name"), "commission" to v), SetOptions.merge()).addOnFailureListener(::fail)
            }) { Text("💾 حفظ النسبة") }
            Field(pay, "المبلغ المسدد للتاجر") { pay = it }
            val amount = pay.toDoubleOrNull() ?: 0.0
            if (amount > 0) ConfirmButton("✅ تسجيل السداد", "تأكيد سداد ${money(amount)} ج.م؟") {
                store.collection("settlements").add(mapOf("merchantId" to id, "amount" to amount,
                    "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { pay = ""; notifyUser(id, "💵 تم السداد", "تم سداد ${money(amount)} ج.م من مستحقاتك") }
                    .addOnFailureListener(::fail)
            }
            HorizontalDivider()
        }
    }
}
