package com.souqelgomaa.app

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

// تاريخ ووقت الأوردر
fun orderDate(o: DocumentSnapshot): String = o.getTimestamp("createdAt")?.toDate()?.let {
    java.text.SimpleDateFormat("yyyy/MM/dd - hh:mm a", java.util.Locale("ar", "EG")).format(it)
} ?: o.text("date")

@Composable
fun BestSellers(orders: List<DocumentSnapshot>, staff: List<DocumentSnapshot>, products: List<DocumentSnapshot>) {
    val places = liveDocs("bestPlaces") { db.collection("restaurants") }
    val c = LocalContext.current
    val doc = db.collection("settings").document("stats")
    var stats by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(Unit) {
        val l = doc.addSnapshotListener { s, _ -> stats = s }
        onDispose { l.remove() }
    }
    val from = stats?.getTimestamp("resetAt")?.toDate()
    val hidden = stats?.getBoolean("hidden") == true
    fun save(values: Map<String, Any>) {
        doc.set(values, SetOptions.merge()).addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    val merchants = staff.filter { it.text("role") == "merchant" }
    val staffIds = merchants.map { it.id }.toSet()
    val byId = products.associateBy { it.id }
    val free = places.filter { it.text("merchantId") !in staffIds }
    fun kindOf(t: String) = when (t) { "market" -> "سوبر ماركت"; "restaurant" -> "مطعم"; else -> "تاجر" }
    // المتجر: رقمه ← (اسمه، نوعه)
    val shops = merchants.associate { it.id to (it.text("storeName").ifEmpty { it.text("name") } to kindOf(it.text("business"))) } +
        free.associate { it.id to (it.text("name") to kindOf(if (it.text("type") == "market") "market" else "restaurant")) }
    fun shopOf(merchant: String, product: String): String =
        if (merchant in staffIds) merchant else byId[product]?.text("restaurantId").orEmpty().takeIf { it in shops } ?: ""
    val sold = mutableMapOf<Pair<String, String>, Int>() // (المتجر، المنتج)
    val info = mutableMapOf<Pair<String, String>, String>() // رقم المنتج
    orders.filter { it.text("status") !in listOf("cancelled", "failed", "returned") }
        .filter { from == null || it.getTimestamp("createdAt")?.toDate()?.after(from) == true }
        .forEach { o ->
            (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                val id = it["id"]?.toString().orEmpty()
                val key = shopOf(it["merchantId"]?.toString().orEmpty(), id) to it["name"].toString()
                sold[key] = (sold[key] ?: 0) + (it["qty"]?.toString()?.toIntOrNull() ?: 1)
                info[key] = id
            }
        }
    val all = sold.entries.sortedByDescending { it.value }
    fun shopName(id: String) = shops[id]?.first ?: "المتجر الرئيسي"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🏆 الأكثر مبيعًا", fontSize = 20.sp)
        Row {
            TextButton({
                if (all.isEmpty()) c.toast("مفيش بيانات تتحفظ")
                else {
                    val report = "الأكثر مبيعًا - سوق الجمعة\n" + all.joinToString("\n") { "${it.key.second} (${shopName(it.key.first)}) × ${it.value}" }
                    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, report), "حفظ التقرير"))
                }
            }) { Text("💾 حفظ") }
            TextButton({ save(mapOf("hidden" to !hidden)) }) { Text(if (hidden) "👁️ إظهار" else "🙈 إخفاء") }
            ConfirmButton("🗑️ مسح", "تبدأ العد من الصفر؟ الأوردرات نفسها مش هتتمسح.") {
                save(mapOf("resetAt" to FieldValue.serverTimestamp()))
            }
        }
        if (from != null) TextButton({ save(mapOf("resetAt" to FieldValue.delete())) }) { Text("↩️ استرجاع كل البيانات") }
        if (hidden) Text("البيانات مخفية")
        else if (all.isEmpty()) Text("مفيش مبيعات لسه")
        else Table(listOf("المنتج" to 200.dp, "المتجر" to 130.dp, "القسم" to 110.dp, "السعر" to 80.dp, "المباع" to 70.dp), all.map { e ->
            val p = byId[info[e.key]]
            listOf(cell(e.key.second), cell(shopName(e.key.first)),
                cell(p?.let { it.text("section").ifEmpty { it.text("categoryName") } }.orEmpty()),
                cell(p?.text("price").orEmpty().ifEmpty { p?.get("price")?.toString().orEmpty() }), cell("${e.value}"))
        })
        if (!hidden) {
            Text("🏪 التجار والمطاعم والسوبر ماركت", fontSize = 20.sp)
            val totals = shops.keys.associateWith { id -> all.filter { it.key.first == id }.sumOf { it.value } }
            Text("شغال: ${totals.count { it.value > 0 }} | مش شغال: ${totals.count { it.value == 0 }}")
            totals.entries.sortedByDescending { it.value }.forEach { (id, total) ->
                val own = products.filter { it.text("merchantId") == id || it.text("restaurantId") == id }.map { it.text("name") }
                val counts = own.associateWith { 0 } + all.filter { it.key.first == id }.associate { it.key.second to it.value }
                Text("${shopName(id)} — ${shops[id]?.second} | المباع: $total " + if (total > 0) "🟢 شغال" else "🔴 مش شغال", fontSize = 16.sp)
                if (counts.isEmpty()) Text("مفيش منتجات")
                else Table(listOf("الصنف" to 220.dp, "عدد المبيعات" to 110.dp),
                    counts.entries.sortedByDescending { it.value }.map { listOf(cell(it.key), cell("${it.value}")) })
            }
        }
    }
}