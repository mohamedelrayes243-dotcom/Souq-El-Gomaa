@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.foundation.lazy.grid.items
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val FOOD_SECTIONS = listOf("مشويات", "شاورما", "بيتزا", "برجر", "وجبات عائلية", "مقبلات", "حلويات", "مشروبات", "أخرى")

private val DEMO = mapOf(
    "مطعم البركة" to listOf("كفتة مشوية" to 120, "فراخ مشوية" to 160, "طبق أرز" to 30),
    "بيتزا الجمعة" to listOf("بيتزا مارجريتا" to 90, "بيتزا فراخ" to 130, "فطيرة جبنة" to 70),
    "كشري الأصيل" to listOf("كشري وسط" to 30, "كشري كبير" to 45, "رز باللبن" to 25),
    "برجر هاوس" to listOf("برجر لحمة" to 110, "برجر فراخ" to 95, "بطاطس" to 35),
    "شاورما الشام" to listOf("ساندوتش شاورما" to 65, "وجبة شاورما" to 120, "بطاطس بالثومية" to 40),
    "أسماك البحر" to listOf("بلطي مشوي" to 140, "جمبري مقلي" to 220, "أرز صيادية" to 40),
    "فول وطعمية" to listOf("ساندوتش فول" to 10, "ساندوتش طعمية" to 10, "طبق فول" to 25),
    "حلويات السلطان" to listOf("كنافة" to 80, "بسبوسة" to 60, "جلاش" to 75),
    "مشويات الريف" to listOf("ريش ضاني" to 250, "طرب" to 180, "طحينة" to 20),
    "عصائر الفرسان" to listOf("عصير مانجو" to 40, "عصير قصب" to 15, "كوكتيل" to 55))

private fun foodData(name: String, price: Double, restaurant: String, restaurantName: String, image: String = "") = mapOf(
    "name" to name, "price" to price, "restaurantId" to restaurant, "categoryId" to "", "categoryName" to restaurantName,
    "description" to "من $restaurantName", "image" to image, "imageUrl" to image, "stock" to 100, "active" to true,
    "showOnHome" to false, "discountActive" to false, "createdAt" to FieldValue.serverTimestamp())

@Composable
fun RestaurantsScreen(open: (String) -> Unit) {
    val all = liveDocs("restaurants") { db.collection("restaurants").whereEqualTo("active", true) }.filter { it.text("type") != "market" }
    var chosen by remember { mutableStateOf("") }
    val current = all.find { it.id == chosen } ?: all.firstOrNull()
    if (current == null) { Text("لسه مفيش مطاعم", Modifier.padding(24.dp)); return }
    var q by remember(current.id) { mutableStateOf("") }
    var section by remember(current.id) { mutableStateOf("") }
    val dishes = Store.products.filter { it.extra["restaurantId"] == current.id }
    val sections = FOOD_SECTIONS.filter { s -> dishes.any { it.extra["section"] == s } }
    val shown = dishes.filter { (section.isEmpty() || it.extra["section"] == section) && productMatches(q, it) }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
        contentPadding = PaddingValues(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🍽️ اختار المطعم", fontSize = 19.sp)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    all.forEach { r -> FilterChip(current.id == r.id, { chosen = r.id }, { Text(r.text("name")) }, Modifier.padding(3.dp)) }
                }
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(current.text("name"), fontSize = 22.sp)
                            Text("📍 ${current.text("address")}")
                            if (current.text("stars").isNotEmpty()) Text("⭐ ${current.text("stars")}")
                            if (current.text("time").isNotEmpty()) Text("⏱ ${current.text("time")} دقيقة")
                        }
                        if (current.text("image").isNotEmpty()) coil.compose.AsyncImage(current.text("image"), null, Modifier.size(80.dp))
                    }
                }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("🔍 ابحث في المطعم...") })
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    (listOf("") + sections).forEach { s -> FilterChip(section == s, { section = s }, { Text(s.ifEmpty { "الكل" }) }, Modifier.padding(3.dp)) }
                }
            }
        }
        items(shown.size, key = { shown[it].id }) { n -> DealCard(shown[n], open, Modifier.fillMaxWidth()) }
    }
}

@Composable
fun AdminRestaurants(auth: FirebaseAuth, db: FirebaseFirestore, market: Boolean = false) {
    val kind = if (market) "السوبر ماركت" else "المطعم"
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = liveDocs("adminRestaurants") { db.collection("restaurants") }.filter { (it.text("type") == "market") == market }
    var chosen by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var newAddress by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(newName, "اسم $kind الجديد") { newName = it }
        Field(newAddress, "العنوان") { newAddress = it }
        Big("➕ إضافة $kind") {
            if (newName.isNotBlank()) db.collection("restaurants").add(mapOf("name" to newName.trim(),
                "address" to newAddress.trim(), "active" to true, "type" to if (market) "market" else "food"))
                .addOnSuccessListener { chosen = it.id; newName = ""; newAddress = "" }.addOnFailureListener(::fail)
        }
        if (!market && all.isEmpty()) Big("إضافة 10 مطاعم تجريبية") {
            val batch = db.batch()
            DEMO.entries.forEachIndexed { i, (name, items) ->
                val r = db.collection("restaurants").document("demo$i")
                batch.set(r, mapOf("name" to name, "address" to "الشرقية", "active" to true))
                items.forEachIndexed { j, (food, price) ->
                    batch.set(db.collection("products").document("demo${i}_$j"), foodData(food, price.toDouble(), r.id, name))
                }
            }
            batch.commit().addOnSuccessListener { c.toast("اتضافوا") }.addOnFailureListener(::fail)
        }
        if (market && all.isEmpty()) Big("إضافة سوبر ماركت تجريبي") {
            val r = db.collection("restaurants").document("market_demo")
            val batch = db.batch()
            batch.set(r, mapOf("name" to "ماركت الجمعة", "address" to "الشرقية", "active" to true, "type" to "market"))
            listOf("سكر 1ك" to 35, "لبن 1ل" to 40, "مياه معدنية" to 8, "طماطم 1ك" to 15, "فراخ مجمدة" to 110, "مسحوق غسيل" to 90)
                .zip(listOf("بقالة", "ألبان وجبن", "مشروبات", "خضار وفاكهة", "مجمدات", "منظفات")).forEachIndexed { i, (item, part) ->
                    batch.set(db.collection("products").document("market_demo_$i"),
                        foodData(item.first, item.second.toDouble(), r.id, "ماركت الجمعة") + ("section" to part))
                }
            batch.commit().addOnSuccessListener { c.toast("اتضاف") }.addOnFailureListener(::fail)
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            all.filter { matches(adminQ, it.text("name")) }.sortedBy { it.text("name") }.forEach { r -> FilterChip(chosen == r.id, { chosen = r.id }, { Text(r.text("name")) }, Modifier.padding(3.dp)) }
        }
        val current = all.find { it.id == chosen }
        if (current != null) key(current.id) { RestaurantEditor(current, auth, db, scope) }
    }
}

@Composable
private fun RestaurantEditor(r: DocumentSnapshot, auth: FirebaseAuth, db: FirebaseFirestore, scope: kotlinx.coroutines.CoroutineScope) {
    val c = LocalContext.current
    val items = liveDocs("food${r.id}") { db.collection("products").whereEqualTo("restaurantId", r.id) }
    var name by remember { mutableStateOf(r.text("name")) }
    var address by remember { mutableStateOf(r.text("address")) }
    var food by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val market = r.text("type") == "market"
    var section by remember { mutableStateOf(if (market) MARKET_SECTIONS.first() else FOOD_SECTIONS.first()) }
    var logo by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    fun fail(e: Exception) { busy = false; c.toast("تعذر: ${e.message}") }
    fun save(url: String, value: Double) {
        db.collection("products").add(foodData(food.trim(), value, r.id, name, url) + mapOf("section" to section))
            .addOnSuccessListener { food = ""; price = ""; image = null; busy = false; c.toast("اتضاف") }
            .addOnFailureListener(::fail)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(name, "اسم المطعم") { name = it }
        Field(address, "العنوان") { address = it }
        Big("حفظ بيانات المطعم") { r.reference.update("name", name.trim(), "address", address.trim()).addOnFailureListener(::fail) }
        val cover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                logo = true
                scope.launch {
                    try {
                        val url = withContext(Dispatchers.IO) {
                            upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                        }
                        r.reference.update("image", url)
                    } catch (e: Exception) { fail(e) }
                    logo = false
                }
            }
        }
        run {
            Big(if (logo) "جاري الرفع..." else "🖼️ صورة أو شعار المكان") { cover.launch("image/*") }
            ConfirmButton("🗑️ مسح المكان", "تمسح $name؟") { r.reference.delete().addOnFailureListener(::fail) }
        }
        run {
            var time by remember { mutableStateOf(r.text("time")) }
            var stars by remember { mutableStateOf(r.text("stars")) }
            listOf("open" to "مفتوح", "fast" to "توصيل سريع", "active" to "ظاهر للعملاء").forEach { (field, label) ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    Switch(r.getBoolean(field) ?: (field != "fast"), { r.reference.update(field, it).addOnFailureListener(::fail) })
                }
            }
            Field(time, "وقت التوصيل بالدقايق (مثلاً 25 - 35)") { time = it }
            Field(stars, "التقييم (مثلاً 4.8)") { stars = it }
            Big("💾 حفظ الوقت والتقييم") { r.reference.update("time", time.trim(), "stars", stars.trim()).addOnFailureListener(::fail) }
            Text("عدد المنتجات: ${items.size}")
        }
        var find by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        val change = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val id = target
            if (uri != null && id.isNotEmpty()) auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                scope.launch {
                    try {
                        val url = withContext(Dispatchers.IO) {
                            upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                        }
                        db.collection("products").document(id).update("image", url, "imageUrl", url)
                            .addOnSuccessListener { c.toast("اتحفظت الصورة") }.addOnFailureListener(::fail)
                    } catch (e: Exception) { fail(e) }
                }
            }.addOnFailureListener(::fail)
        }
        HorizontalDivider()
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            (if (market) MARKET_SECTIONS else FOOD_SECTIONS).forEach { s -> FilterChip(section == s, { section = s }, { Text(s) }, Modifier.padding(3.dp)) }
        }
        Field(food, "اسم المنتج") { food = it }
        Field(price, "السعر") { price = it }
        Big(if (image == null) "📷 صورة من الموبايل" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        Big(if (busy) "جاري الحفظ..." else "➕ إضافة المنتج") {
            val value = price.toDoubleOrNull()
            val uri = image
            if (busy) return@Big
            if (food.isBlank() || value == null) { c.toast("اكتب الاسم والسعر"); return@Big }
            busy = true
            if (uri == null) save("", value)
            else auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                scope.launch {
                    try {
                        val url = withContext(Dispatchers.IO) {
                            upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                        }
                        save(url, value)
                    } catch (e: Exception) { fail(e) }
                }
            }.addOnFailureListener(::fail)
        }
        Field(find, "🔍 ابحث في المنتجات") { find = it }
        items.filter { matches(find, it.text("name")) }.sortedBy { it.text("name") }.forEach { p ->
            key(p.id) {
                var percent by remember { mutableStateOf("") }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        val on = p.getBoolean("discountActive") == true
                        Text("${p.text("name")} — ${p.text("price")} ج.م" + if (on) " (خصم ${p.text("discountValue")}%)" else "")
                        val picture = p.text("imageUrl").ifEmpty { p.text("image") }
                        if (picture.isNotEmpty()) coil.compose.AsyncImage(picture, null, Modifier.fillMaxWidth().height(110.dp))
                        TextButton({ target = p.id; change.launch("image/*") }) { Text(if (picture.isEmpty()) "📷 إضافة صورة" else "📷 تغيير الصورة") }
                        var newPrice by remember { mutableStateOf(p.text("price")) }
                        Field(newPrice, "السعر") { newPrice = it }
                        TextButton({ newPrice.toDoubleOrNull()?.let { v -> p.reference.update("price", v).addOnFailureListener(::fail) } }) { Text("💾 حفظ السعر") }
                        Field(percent, "نسبة العرض %") { percent = it }
                        Row {
                            TextButton({
                                val v = percent.toDoubleOrNull()
                                if (v != null && v > 0 && v <= 100) p.reference.update("discountActive", true,
                                    "discountType", "percentage", "discountValue", v, "discountStartAt", null, "discountEndAt", null)
                                    .addOnFailureListener(::fail)
                            }) { Text("تفعيل العرض") }
                            TextButton({ p.reference.update("discountActive", false).addOnFailureListener(::fail) }) { Text("إيقاف") }
                        }
                        ConfirmButton("🗑️ إزالة", "تمسح ${p.text("name")}؟") { p.reference.delete().addOnFailureListener(::fail) }
                    }
                }
            }
        }
    }
}