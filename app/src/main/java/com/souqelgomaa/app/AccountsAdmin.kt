package com.souqelgomaa.app

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

var business by mutableStateOf("")

private val ROLES = listOf("merchant" to "🏪 تاجر", "courier" to "🛵 مندوب", "support" to "🎧 خدمة عملاء",
    "market" to "🛒 سوبر ماركت", "restaurant" to "🍽️ مطعم")

@Composable
fun AccountsAdmin(db: FirebaseFirestore) {
    val c = LocalContext.current
    var role by remember { mutableStateOf("merchant") }
    var name by remember(role) { mutableStateOf("") }
    var shop by remember(role) { mutableStateOf("") }
    var phone by remember(role) { mutableStateOf("") }
    var pass by remember(role) { mutableStateOf("") }
    var address by remember(role) { mutableStateOf("") }
    var areas by remember(role) { mutableStateOf(listOf<String>()) }
    var place by remember(role) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val staff = liveDocs("accStaff") { db.collection("staff") }
    val couriers = liveDocs("accCouriers") { db.collection("couriers") }
    val support = liveDocs("accSupport") { db.collection("support_agents") }
    val places = liveDocs("accPlaces") { db.collection("restaurants") }
    val store = role == "market" || role == "restaurant"
    val collection = when (role) { "courier" -> "couriers"; "support" -> "support_agents"; else -> "staff" }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")

    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            ROLES.forEach { (v, l) -> FilterChip(role == v, { role = v }, { Text(l) }, Modifier.padding(2.dp)) }
        }
        SoftCard {
            Text("➕ حساب جديد", fontSize = 18.sp, color = Green)
            Field(name, "الاسم") { name = it }
            if (role == "merchant") Field(shop, "اسم المتجر") { shop = it }
            Field(phone, "رقم الموبايل") { phone = it }
            Secret(pass, "كلمة المرور (6 على الأقل)") { pass = it }
            Field(address, if (role == "courier") "العنوان (إجباري)" else "العنوان") { address = it }
            if (role == "courier") Row(Modifier.horizontalScroll(rememberScrollState())) {
                areaList().forEach { a -> FilterChip(a in areas, { areas = if (a in areas) areas - a else areas + a }, { Text(a) }, Modifier.padding(2.dp)) }
            }
            if (store) {
                Text(if (role == "market") "اختار السوبر ماركت بتاعه" else "اختار المطعم بتاعه")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    places.filter { (it.text("type") == "market") == (role == "market") }.forEach { p ->
                        FilterChip(place == p.id, { place = p.id }, { Text(p.text("name")) }, Modifier.padding(2.dp))
                    }
                }
            }
            var cat by remember { mutableStateOf("") }
            if (role == "merchant") {
                Text("القسم اللي هيشتغل فيه")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Store.categories.forEach { k -> FilterChip(cat == k.id, { cat = k.id }, { Text(k.name) }, Modifier.padding(2.dp)) }
                }
            }
            YellowButton(if (busy) "جاري الحفظ..." else "إنشاء الحساب", !busy) {
                val missing = name.isBlank() || phone.length < 8 || pass.length < 6 || (store && place.isEmpty()) ||
                    (role == "merchant" && (shop.isBlank() || cat.isEmpty())) || (role == "courier" && (address.isBlank() || areas.isEmpty()))
                if (missing) c.toast("كمّل البيانات") else {
                    busy = true
                    val chosen = places.find { it.id == place }
                    val data = mutableMapOf<String, Any>("name" to name.trim(), "phone" to phone.trim(), "address" to address.trim(),
                        "status" to "approved", "createdAt" to FieldValue.serverTimestamp())
                    if (role == "courier") data["areas"] = areas
                    if (collection == "staff") {
                        data["role"] = "merchant"
                        data["business"] = if (store) role else ""
                        if (role == "merchant") {
                            data["categoryId"] = cat
                            data["categoryName"] = Store.categories.find { it.id == cat }?.name.orEmpty()
                        }
                        data["storeName"] = chosen?.text("name") ?: shop.trim()
                    }
                    // المطعم والسوبر ماركت بيدخلوا بنفس طريقة دخول التاجر
                    createStaffAccount(c, if (collection == "staff") "merchant" else role, phone, pass, collection, data) { ok ->
                        busy = false
                        if (ok) {
                            if (chosen != null) {
                                val uidQuery = db.collection("staff").whereEqualTo("phone", phone.trim())
                                uidQuery.get().addOnSuccessListener { found ->
                                    val id = found.documents.firstOrNull { it.text("business") == role }?.id ?: return@addOnSuccessListener
                                    db.collection("products").whereEqualTo("restaurantId", chosen.id).get().addOnSuccessListener { list ->
                                        val batch = db.batch()
                                        batch.update(chosen.reference, "merchantId", id)
                                        list.documents.take(400).forEach { batch.update(it.reference, "merchantId", id) }
                                        batch.commit().addOnFailureListener(::fail)
                                    }
                                }.addOnFailureListener(::fail)
                            }
                            name = ""; shop = ""; phone = ""; pass = ""; address = ""; areas = emptyList(); place = ""
                        }
                    }
                }
            }
        }
        val rows = when (role) {
            "courier" -> couriers
            "support" -> support
            else -> staff.filter { it.text("role") == "merchant" && it.text("business") == (if (store) role else "") }
        }
        Text("الحسابات (${rows.size})", fontSize = 18.sp, color = Green)
        Table(listOf("الاسم" to 120.dp, "المتجر" to 130.dp, "الموبايل" to 120.dp, "العنوان" to 140.dp, "الحالة" to 120.dp, "مسح" to 110.dp),
            rows.map { d ->
                val on = d.text("status") == "approved"
                val state: @Composable () -> Unit = {
                    Column {
                        Switch(on, { d.reference.update("status", if (it) "approved" else "stopped").addOnFailureListener(::fail) })
                        Text(if (on) "شغال" else "موقوف", color = if (on) Green else Color(0xFFD32F2F), fontSize = 12.sp)
                    }
                }
                val delete: @Composable () -> Unit = {
                    ConfirmButton("🗑️ مسح", "تمسح حساب ${d.text("name")}؟") { d.reference.delete().addOnFailureListener(::fail) }
                }
                listOf(cell(d.text("name")), cell(d.text("storeName")), cell(d.text("phone")), cell(d.text("address")), state, delete)
            })
    }
}