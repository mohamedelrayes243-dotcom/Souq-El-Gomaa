@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

// إشعار داخل التطبيق (بيظهر بعداد أحمر)
fun notifyUser(userId: String, title: String, body: String) {
    if (userId.isNotEmpty()) db.collection("notifications").add(mapOf("userId" to userId, "title" to title,
        "body" to body, "read" to false, "createdAt" to FieldValue.serverTimestamp()))
}

@Composable
fun areaList(): List<String> {
    val docs = liveDocs("areas") { db.collection("settings") }
    val saved = (docs.find { it.id == "areas" }?.get("list") as? List<*>).orEmpty().map { it.toString() }
    return (SHARQIA + saved).distinct()
}

@Composable
fun AreaPicker(selected: String, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text("اختار منطقتك")
    Box {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text("📍 " + selected.ifEmpty { "دوس واختار المنطقة" } + "  ▼") }
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
            areaList().forEach { a -> DropdownMenuItem({ Text(a) }, { pick(a); open = false }) }
        }
    }
}

// مدن ومراكز الشرقية
private val SHARQIA = listOf("مدينة ديرب نجم", "صافور", "الزقازيق", "العاشر من رمضان", "منيا القمح", "بلبيس",
    "مشتول السوق", "القنايات", "أبو حماد", "القرين", "ههيا", "أبو كبير", "فاقوس", "الصالحية الجديدة",
    "الإبراهيمية", "كفر صقر", "أولاد صقر", "الحسينية", "صان الحجر", "منشأة أبو عمر")

// كل بيانات الطلب في نص الإشعار
fun orderDetails(order: Map<String, Any?>, area: String): String {
    val items = (order["items"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
    val when_ = java.text.SimpleDateFormat("yyyy/MM/dd - hh:mm a", java.util.Locale("ar", "EG")).format(java.util.Date())
    return "رقم الطلب: ${order["code"]}\n🕒 $when_\nالعميل: ${order["name"]}\nالموبايل: ${order["phone"]}\n" +
        (if (area.isEmpty()) "" else "المنطقة: $area\n") + "العنوان: ${order["governorate"]} - ${order["city"]} - ${order["address"]}\n" +
        (order["landmark"]?.toString().orEmpty().let { if (it.isBlank()) "" else "الموقع: $it\n" }) +
        items.joinToString("\n") { "• ${it["name"]} ×${it["qty"]} — ${it["price"]} ج.م" } +
        "\nالتوصيل: ${order["deliveryFee"]} ج.م\nالإجمالي: ${order["total"]} ج.م\nالدفع: ${order["pay"]}"
}

// يحدد مندوب المنطقة، ويسجل الأوردر، ويبلغ المندوب والتجار
fun sendOrder(order: Map<String, Any?>, area: String, merchants: List<String>, ok: () -> Unit, fail: () -> Unit) {
    fun save(courier: DocumentSnapshot?) {
        val data = order.toMutableMap()
        data["area"] = area
        data["courierId"] = ""
        data["merchantIds"] = merchants
        if (courier != null) {
            data["courierId"] = courier.id
            data["courierName"] = courier.text("name")
            data["courierPhone"] = courier.text("phone")
        }
        db.collection("orders").add(data).addOnSuccessListener {
            val items = (order["items"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            fun names(list: List<Map<*, *>>) = list.joinToString("، ") { "${it["name"]} ×${it["qty"]}" }
            val details = orderDetails(order, area)
            notifyUser(order["userId"]?.toString().orEmpty(), "✅ استلمنا طلبك", details)
            notifyUser(ADMIN_ID, "🔴 أوردر جديد", details)
            // لو المنطقة ملهاش مندوب، يوصل لكل المناديب المقبولين
            if (courier != null) notifyUser(courier.id, "🔴 أوردر جديد", details)
            else db.collection("couriers").whereEqualTo("status", "approved").get()
                .addOnSuccessListener { s -> s.documents.forEach { notifyUser(it.id, "🔴 أوردر جديد", details) } }
            merchants.forEach { notifyUser(it, "🔴 أوردر جديد", details) }
            ok()
        }.addOnFailureListener { fail() }
    }
    if (area.isEmpty()) { save(null); return }
    db.collection("couriers").whereArrayContains("areas", area).get()
        .addOnSuccessListener { s -> save(s.documents.firstOrNull { it.text("status") == "approved" }) }
        .addOnFailureListener { save(null) }
}

// قبول التاجر أو تجهيز الأوردر، مع إرسال موقع المحل للمندوب
fun merchantStep(o: DocumentSnapshot, uid: String, ready: Boolean, fail: (String) -> Unit) {
    db.collection("staff").document(uid).get().addOnSuccessListener { m ->
        val pickup = mapOf("name" to m.text("storeName").ifEmpty { m.text("name") }, "phone" to m.text("phone"), "location" to m.text("location"))
        db.collection("merchants").document(uid).get().addOnCompleteListener { r ->
        val rate = if (r.isSuccessful) r.result?.num("commission") else null
        db.runTransaction { t ->
            val now = t.get(o.reference)
            check(now.text("status") in listOf("pending", "confirmed", "preparing")) { "حالة الأوردر اتغيرت" }
            val all = (now.get("merchantIds") as? List<*>).orEmpty()
            val done = ((now.get("readyBy") as? List<*>).orEmpty() + if (ready) listOf(uid) else emptyList()).distinct()
            val status = if (ready && done.containsAll(all)) "ready" else "preparing"
            t.update(o.reference, FieldPath.of("pickups", uid), pickup)
            t.update(o.reference, "status", status, "readyBy", done)
            if (rate != null && (now.get("rates") as? Map<*, *>)?.containsKey(uid) != true)
                t.update(o.reference, FieldPath.of("rates", uid), rate)
            status
        }.addOnSuccessListener { status ->
            val code = o.text("code")
            val place = "${pickup["name"]} - ${pickup["phone"]} ${pickup["location"]}"
            val title = if (status == "ready") "✅ الأوردر جاهز" else "👨‍🍳 الأوردر بيتجهز"
            notifyUser(o.text("courierId"), title, "$code\n$place")
            notifyUser(o.text("userId"), title, code)
        }.addOnFailureListener { fail("تعذر: ${it.message}") }
        }
    }.addOnFailureListener { fail("تعذر قراءة بيانات المتجر: ${it.message}") }
}

@Composable
fun StoreLocation(uid: String) {
    val c = LocalContext.current
    val me = liveDocs("staff") { db.collection("staff").whereEqualTo(FieldPath.documentId(), uid) }.firstOrNull()
    Text(if (me?.text("location").isNullOrEmpty()) "⚠️ سجّل موقع متجرك" else "✅ موقع المتجر متسجل")
    LocationButton(me?.text("location").orEmpty()) { place ->
        db.collection("staff").document(uid).update("location", place)
            .addOnFailureListener { c.toast("تعذر حفظ الموقع: ${it.message}") }
    }
}

@Composable
fun Pickups(o: DocumentSnapshot) {
    val c = LocalContext.current
    (o.get("pickups") as? Map<*, *>)?.values?.filterIsInstance<Map<*, *>>()?.forEach { p ->
        Text("🏪 ${p["name"]} | ${p["phone"]}")
        val place = p["location"]?.toString().orEmpty()
        if (place.startsWith("http")) TextButton({ c.view(place) }) { Text("📍 موقع المتجر") }
        else if (place.isNotEmpty()) Text("📍 $place")
    }
}

// للمدير: تحديد مناطق كل مندوب
@Composable
fun CourierAreas(couriers: List<DocumentSnapshot>) {
    val c = LocalContext.current
    val areas = areaList()
    var new by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    Text("🗺️ مناطق المناديب", style = MaterialTheme.typography.titleLarge)
    Field(new, "إضافة قرية أو منطقة") { new = it }
    Big("إضافة المنطقة") {
        if (new.isNotBlank()) (couriers.firstOrNull()?.reference?.firestore ?: db).collection("settings").document("areas")
            .set(mapOf("list" to FieldValue.arrayUnion(new.trim())), SetOptions.merge())
            .addOnSuccessListener { new = "" }.addOnFailureListener(::fail)
    }
    couriers.forEach { k ->
        Text("🛵 ${k.text("name")}")
        val mine = (k.get("areas") as? List<*>).orEmpty()
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            areas.forEach { a ->
                FilterChip(a in mine, {
                    // كل منطقة ليها مندوب واحد
                    if (a !in mine) couriers.forEach { it.reference.update("areas", FieldValue.arrayRemove(a)) }
                    k.reference.update("areas", if (a in mine) FieldValue.arrayRemove(a) else FieldValue.arrayUnion(a))
                        .addOnFailureListener(::fail)
                }, { Text(a) }, Modifier.padding(2.dp))
            }
        }
    }
}

// للمدير: تحويل الأوردر لمندوب تاني
@Composable
fun AssignCourier(o: DocumentSnapshot, couriers: List<DocumentSnapshot>) {
    val c = LocalContext.current
    Text("المنطقة: ${o.text("area")} | المندوب: ${o.text("courierName").ifEmpty { "لسه" }}")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        couriers.filter { it.text("status") == "approved" }.forEach { k ->
            FilterChip(o.text("courierId") == k.id, {
                o.reference.update(mapOf("courierId" to k.id, "courierName" to k.text("name"), "courierPhone" to k.text("phone")))
                    .addOnSuccessListener { notifyUser(k.id, "🔴 أوردر ليك", "${o.text("code")} - ${o.text("area")}") }
                    .addOnFailureListener { c.toast("تعذر: ${it.message}") }
            }, { Text(k.text("name")) }, Modifier.padding(2.dp))
        }
    }
}

// للمدير: ربط كل مطعم بحساب صاحبه، ووجباته كلها تتبعه
@Composable
fun RestaurantOwners(store: com.google.firebase.firestore.FirebaseFirestore) {
    val c = LocalContext.current
    val restaurants = liveDocs("ro") { store.collection("restaurants") }
    val merchants = liveDocs("rm") { store.collection("staff") }
        .filter { it.text("role") == "merchant" && it.text("status") == "approved" }
    Text("🔗 ربط المطاعم بأصحابها", style = MaterialTheme.typography.titleLarge)
    restaurants.forEach { r ->
        Text("🍽️ ${r.text("name")}")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            merchants.forEach { m ->
                FilterChip(r.text("merchantId") == m.id, {
                    store.collection("products").whereEqualTo("restaurantId", r.id).get().addOnSuccessListener { meals ->
                        val batch = store.batch()
                        batch.update(r.reference, "merchantId", m.id)
                        meals.documents.take(400).forEach { batch.update(it.reference, "merchantId", m.id) }
                        batch.commit().addOnSuccessListener { c.toast("تم الربط") }
                            .addOnFailureListener { c.toast("تعذر: ${it.message}") }
                    }.addOnFailureListener { c.toast("تعذر: ${it.message}") }
                }, { Text(m.text("storeName").ifEmpty { m.text("name") }) }, Modifier.padding(2.dp))
            }
        }
    }
}