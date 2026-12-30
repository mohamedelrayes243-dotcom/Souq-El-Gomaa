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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// التاجر يطلب عرض مدفوع على الصفحة الرئيسية
@Composable
fun HomeOfferForm(uid: String, merchant: String, products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    var product by remember { mutableStateOf("") }
    var slot by remember { mutableStateOf("banner") }
    var f by remember { mutableStateOf(List(6) { "" }) }
    var image by remember { mutableStateOf<Uri?>(null) }
    var daily by remember { mutableStateOf(false) }
    val unit = if (daily) Config.texts["dayPrice"]?.trim()?.toIntOrNull() ?: hourPrice() * 24 else hourPrice()
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("⭐ عرض خاص في الرئيسية (مدفوع)", fontSize = 20.sp)
        SouqPicker(products, product) { product = it }
        Row { listOf("food" to "مربع الأكل", "cats" to "مربع الأقسام", "banner" to "بنر").forEach { (v, l) ->
            androidx.compose.material3.FilterChip(slot == v, { slot = v }, { Text(l) }, Modifier.padding(3.dp)) } }
        Row { listOf(false to "بالساعة", true to "باليوم").forEach { (v, l) ->
            androidx.compose.material3.FilterChip(daily == v, { daily = v }, { Text(l) }, Modifier.padding(3.dp)) } }
        Text("السعر $unit ج.م — التكلفة ${(f[4].toIntOrNull() ?: 0) * unit} ج.م")
        listOf("تفاصيل العرض", "نسبة الخصم %", "ملاحظة للمدير (اختياري)", "نسبة العمولة المقترحة %",
            if (daily) "عدد أيام الإعلان" else "عدد ساعات الإعلان", "رابط فيديو قصير (اختياري)").forEachIndexed { i, l ->
            Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
        }
        Big(if (image == null) "📷 صورة العرض" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val p = products.find { it.id == product }
            val discount = f[1].toDoubleOrNull()
            val fee = (f[4].toIntOrNull() ?: 0) * unit
            val rate = f[3].toDoubleOrNull()
            val days = f[4].toIntOrNull()?.times(if (daily) 24 else 1)
            val uri = image
            if (p == null || uri == null || f[0].isBlank() || discount == null || discount < 0 || discount >= 100 ||
                rate == null || rate !in 0.0..100.0 || days == null || days !in 1..1440)
                c.toast("كمّل البيانات بشكل صحيح")
            else runCatching { imageData(c, uri) }.onFailure { c.toast("تعذر قراءة الصورة") }.onSuccess { img ->
                busy = true
                db.collection("requests").add(mapOf("type" to "homeoffer", "status" to "pending", "merchantId" to uid,
                    "merchantName" to merchant, "productId" to p.id, "productName" to p.text("name"),
                    "data" to mapOf("details" to f[0], "discount" to discount, "fee" to fee, "rate" to rate,
                        "hours" to days, "slot" to slot, "note" to f[2], "video" to f[5].trim(), "imageData" to img),
                    "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener {
                        busy = false; f = List(6) { "" }; image = null; c.toast("اتبعت للمدير")
                        notifyUser(ADMIN_ID, "🔴 طلب عرض", "التاجر $merchant أضاف عرض خاص")
                    }.addOnFailureListener { busy = false; c.toast("تعذر: ${it.message}") }
            }
        }) { Text("إرسال للموافقة") }
    }
}

// موافقة المدير على العرض المدفوع، ويقدر يعدل المبلغ والنسبة
@Composable
fun HomeOfferRequest(r: DocumentSnapshot, auth: FirebaseAuth, store: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val d = r.get("data") as? Map<*, *> ?: emptyMap<Any, Any>()
    var fee by remember { mutableStateOf(d["fee"]?.toString().orEmpty()) }
    var rate by remember { mutableStateOf(d["rate"]?.toString().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    val bytes = remember(r.id) { d["imageData"]?.toString().orEmpty().substringAfter(",")
        .let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) } }
    fun fail(e: Exception) { busy = false; c.toast("تعذر: ${e.message}") }
    fun answer(ok: Boolean) = notifyUser(r.text("merchantId"), if (ok) "تمت الموافقة على العرض" else "تم رفض العرض",
        if (ok) "${r.text("productName")} — المبلغ $fee ج.م والعمولة $rate%" else r.text("productName"))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⭐ عرض خاص: ${r.text("productName")} — ${r.text("merchantName")}")
            coil.compose.AsyncImage(bytes, null, Modifier.fillMaxWidth().height(150.dp))
            Text("${d["details"]}\nخصم ${d["discount"]}% لمدة ${d["hours"] ?: d["days"]} ${if (d["hours"] != null) "ساعة" else "يوم"}\nالمكان: ${d["slot"] ?: "banner"}")
            Field(fee, "مبلغ الإعلان") { fee = it }
            Field(rate, "نسبة العمولة على العرض %") { rate = it }
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val price = fee.toDoubleOrNull()
                val percent = rate.toDoubleOrNull()
                if (price == null || price < 0 || percent == null || percent !in 0.0..100.0) return@Button c.toast("راجع المبلغ والنسبة").let {}
                busy = true
                auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                    scope.launch {
                        try {
                            val url = withContext(Dispatchers.IO) { upload(bytes, "image/jpeg", t.token!!) }
                            val hours = d["hours"]?.toString()?.toDoubleOrNull()?.toLong()
                                ?: ((d["days"]?.toString()?.toDoubleOrNull()?.toLong() ?: 1L) * 24)
                            val end = com.google.firebase.Timestamp(java.util.Date(System.currentTimeMillis() + hours * 3_600_000L))
                            val batch = store.batch()
                            batch.set(store.collection("ads").document(r.id), mapOf("title" to r.text("productName"),
                                "image" to url, "active" to true, "endAt" to end, "createdAt" to FieldValue.serverTimestamp(),
                                "merchantId" to r.text("merchantId"), "merchantName" to r.text("merchantName"),
                                "productId" to r.text("productId"), "details" to d["details"], "discount" to d["discount"],
                                "video" to d["video"], "fee" to price, "slot" to (d["slot"] ?: "banner")))
                            if ((d["discount"]?.toString()?.toDoubleOrNull() ?: 0.0) > 0) batch.update(store.collection("products").document(r.text("productId")), mapOf(
                                "discountActive" to true, "discountType" to "percentage", "discountValue" to d["discount"],
                                "discountStartAt" to null, "discountEndAt" to end, "offerRate" to percent, "offerEndAt" to end))
                            batch.update(r.reference, mapOf("status" to "approved", "data.imageData" to ""))
                            batch.commit().addOnSuccessListener { answer(true) }.addOnFailureListener { fail(it) }
                        } catch (e: Exception) { fail(e) }
                    }
                }.addOnFailureListener { fail(it) }
            }) { Text("✔ موافقة") }
            OutlinedButton({
                r.reference.update("status", "rejected").addOnSuccessListener { answer(false) }.addOnFailureListener { fail(it) }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text("✖ رفض") }
        }
    }
}

// طلبات العميل الشغالة، بتظهر جوه الإشعارات
@Composable
fun CustomerStrip(open: () -> Unit) {
    val uid = auth.currentUser?.uid ?: return
    val c = LocalContext.current
    val orders = liveDocs("cs$uid") { db.collection("orders").whereEqualTo("userId", uid) }
    val state = mapOf("pending" to "⏳ مستني القبول", "confirmed" to "✅ اتأكد", "preparing" to "👨‍🍳 اتقبل وبيتجهز",
        "ready" to "✅ جاهز", "shipped" to "🚚 في الطريق ليك")
    orders.filter { it.text("status") !in listOf("delivered", "cancelled", "returned") &&
        "order_${it.id}_${it.text("status")}" !in Seen.hidden }
        .sortedByDescending { it.text("code") }.forEach { o ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Text("📦 طلبك ${o.text("code")}: ${state[o.text("status")] ?: ar(o.text("status"))}")
                    Text("🕒 ${orderDate(o)} — ${o.text("total")} ج.م")
                    Row {
                        TextButton(open) { Text("التفاصيل") }
                        TextButton({ Seen.hide(c, "order_${o.id}_${o.text("status")}") }) { Text("🗑️ مسح") }
                    }
                }
            }
        }
}