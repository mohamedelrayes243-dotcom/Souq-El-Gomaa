@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions

fun googleClient(c: Context): GoogleSignInClient? = if (WEB_CLIENT_ID.isBlank()) null else
    GoogleSignIn.getClient(c, GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(WEB_CLIENT_ID).requestEmail().build())

@Composable
fun SouqGoogleButton(done: () -> Unit) {
    val c = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
            auth.signInWithCredential(GoogleAuthProvider.getCredential(account.idToken, null)).addOnCompleteListener { t ->
                val u = auth.currentUser
                if (t.isSuccessful && u != null) {
                    db.collection("customers").document(u.uid).set(
                        mapOf("name" to (u.displayName ?: ""), "email" to (u.email ?: "")), SetOptions.merge())
                    c.toast("مرحبًا بك ${u.displayName ?: ""}")
                    done()
                } else c.toast("تعذر الدخول بجوجل")
            }
        } catch (e: ApiException) { c.toast("تعذر الدخول بجوجل (كود ${e.statusCode})") }
    }
    OutlinedButton({
        val client = googleClient(c)
        if (client == null) c.toast("دخول جوجل لسه محتاج WEB_CLIENT_ID")
        else launcher.launch(client.signInIntent)
    }, Modifier.fillMaxWidth()) { Text("المتابعة باستخدام Google") }
}

@Composable
fun liveDocs(key: String, query: () -> Query): List<DocumentSnapshot> {
    val c = LocalContext.current
    var list by remember(key) { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(key) {
        val l = query().addSnapshotListener { s, e ->
            if (s != null) list = s.documents
            if (e != null) c.toast("تعذر التحميل: ${e.code}")
        }
        onDispose { l.remove() }
    }
    return list
}

// يعرض الصفحة بعد موافقة المدير بس
@Composable
private fun Gate(role: String, title: String, login: () -> Unit, content: @Composable (String, String, String) -> Unit) {
    val c = LocalContext.current
    val uid = auth.currentUser?.uid
    if (uid == null) {
        Column(Modifier.padding(24.dp)) { Text("سجّل دخول الأول"); Big("تسجيل الدخول", login) }
        return
    }
    var doc by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(uid) {
        val l = db.collection("staff").document(uid).addSnapshotListener { s, e ->
            if (s != null) doc = s
            if (e != null) c.toast("تعذر التحميل: ${e.code}")
        }
        onDispose { l.remove() }
    }
    val d = doc ?: return SkeletonList()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var store by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching { imageData(c, uri) }.onSuccess { photo = it }.onFailure { c.toast("تعذر قراءة الصورة") }
    }
    when {
        !d.exists() -> Text("حساب ال$title بيتعمل من المدير بس. كلّم الإدارة وسجّل دخول بالرقم وكلمة المرور.", Modifier.padding(24.dp))
        d.text("role") != role -> Text("الحساب ده مسجل بدور تاني", Modifier.padding(24.dp))
        d.text("status") == "pending" -> Text("⏳ طلبك مستني موافقة المدير", Modifier.padding(24.dp))
        d.text("status") != "approved" -> Text("الحساب مرفوض أو موقوف", Modifier.padding(24.dp))
        else -> content(uid, d.text("name"), d.text("phone"))
    }
}

fun imageData(c: Context, uri: Uri): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 900) sample *= 2
    val bmp = c.contentResolver.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }!!
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
    return "data:image/jpeg;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
}

@Composable
fun MerchantScreen(login: () -> Unit) = Gate("merchant", "تاجر", login) { uid, merchant, _ ->
    val c = LocalContext.current
    val products = liveDocs("mp$uid") { db.collection("products").whereEqualTo("merchantId", uid) }
    val requests = liveDocs("mr$uid") { db.collection("requests").whereEqualTo("merchantId", uid) }
    var f by remember { mutableStateOf(List(5) { "" }) }
    var selected by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<Category?>(null) }
    var image by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val myCategory = liveDocs("me$uid") { db.collection("staff").whereEqualTo(com.google.firebase.firestore.FieldPath.documentId(), uid) }
        .firstOrNull()?.text("categoryId").orEmpty()
    val allowed = Store.categories.filter { myCategory.isEmpty() || it.id == myCategory }
    LaunchedEffect(myCategory, allowed.size) { if (myCategory.isNotEmpty()) category = allowed.firstOrNull() }
    val places = liveDocs("my$uid") { db.collection("restaurants").whereEqualTo("merchantId", uid) }
    var placeId by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("") }
    var recipe by remember { mutableStateOf("") }
    var colors by remember { mutableStateOf("") }
    var variants by remember { mutableStateOf(mapOf<String, String>()) }
    var clothSizes by remember { mutableStateOf("") }
    var calories by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    val place = places.find { it.id == placeId } ?: places.firstOrNull()
    val myRestaurant = place?.id.orEmpty()
    val store = business == "market" || business == "restaurant"
    val sections = if (business == "market") MARKET_SECTIONS else FOOD_SECTIONS
    val newOrders = panelCount("merchant")
    var tab by remember { mutableStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    fun send(type: String, productId: String, name: String, data: Map<String, Any>, done: () -> Unit = {}) {
        db.collection("requests").add(mapOf("type" to type, "status" to "pending", "merchantId" to uid,
            "merchantName" to merchant, "productId" to productId, "productName" to name, "data" to data,
            "createdAt" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { c.toast("اتبعت للمدير"); notifyUser(ADMIN_ID, "🔴 طلب من تاجر", "التاجر $merchant: $name"); done() }
            .addOnFailureListener { busy = false; c.toast("تعذر الإرسال: ${it.message}") }
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("➕ إضافة", "🏷️ الخصومات والإزالة", "📋 طلباتي", "📦 الأوردرات", "⭐ عرض مدفوع", "💰 كشف الحساب", "📋 منتجاتي والمخزون", "🔥 عروض الجمعة").forEachIndexed { i, t ->
                    val n = if (i == 3) newOrders else if (i == 2) requests.count { it.text("status") == "pending" } else 0
                    FilterChip(tab == i, { tab = i }, { Text(if (n > 0) "$t 🔴 $n" else t) }, Modifier.padding(3.dp))
                }
            }
        }
        if (tab == 0) item {
            Text("➕ إضافة منتج", style = MaterialTheme.typography.titleLarge)
            listOf("اسم المنتج", "السعر", "الكمية", "الوصف", "المواصفات (كل ميزة في سطر)").forEachIndexed { i, l ->
                Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
            }
            if (store) {
                Text(if (business == "market") "اختار السوبر ماركت" else "اختار المطعم")
                if (places.isEmpty()) Text("لسه المدير مربطش مكان بحسابك")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    if (places.size == 1) Text("🔒 " + places[0].text("name"), style = MaterialTheme.typography.titleMedium)
                    else places.forEach { p -> FilterChip(myRestaurant == p.id, { placeId = p.id }, { Text(p.text("name")) }, Modifier.padding(2.dp)) }
                }
                Text(if (business == "market") "أقسام السوبر ماركت" else "أقسام المطعم")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    sections.forEach { s -> FilterChip(section == s, { section = s }, { Text(s) }, Modifier.padding(2.dp)) }
                }
                if (business == "restaurant") {
                    Field(section, "القسم (اختار من فوق أو اكتب قسم جديد)") { section = it }
                    Field(recipe, "المكونات / الريسبي (اختياري)") { recipe = it }
                    Field(calories, "السعرات (اختياري)") { calories = it }
                    Field(protein, "البروتين بالجرام (اختياري)") { protein = it }
                    Field(fat, "الدهون بالجرام (اختياري)") { fat = it }
                }
            } else Row(Modifier.horizontalScroll(rememberScrollState())) {
                allowed.forEach { k -> FilterChip(category?.id == k.id, { category = k }, { Text(k.name) }, Modifier.padding(2.dp)) }
            }
            if (!store) {
                VariantPicker(colors, clothSizes, variants) { a, b, v -> colors = a; clothSizes = b; variants = v }
            }
            Big(if (image == null) "📷 اختيار صورة" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val price = f[1].toDoubleOrNull()
                val stock = f[2].toIntOrNull()
                val uri = image
                val cat = category
                if (f[0].isBlank() || price == null || stock == null || uri == null || (if (store) (if (business == "restaurant") section.isBlank() else section !in sections) || place == null else cat == null)) c.toast("كمّل البيانات والصورة")
                else runCatching { imageData(c, uri) }.onFailure { c.toast("تعذر قراءة الصورة") }.onSuccess { img ->
                    busy = true
                    send("add", "", f[0].trim(), mapOf("name" to f[0].trim(), "price" to price, "stock" to stock,
                        "description" to f[3], "specs" to f[4], "categoryId" to (if (store) "" else cat!!.id), "categoryName" to (if (store) place!!.text("name") else cat!!.name),
                        "section" to (if (store) section else ""), "imageData" to img,
                        "restaurantId" to myRestaurant, "colors" to colors,
                        "variantStock" to combos(colors.split(",").filter { it.isNotEmpty() }, clothSizes.split(",").filter { it.isNotEmpty() })
                            .mapNotNull { k -> variants[k]?.toIntOrNull()?.let { "$k=$it" } }.joinToString(";"), "clothSizes" to clothSizes, "recipe" to recipe.trim(), "calories" to calories.trim(),
                        "protein" to protein.trim(), "fat" to fat.trim())) {
                        colors = ""; clothSizes = ""; variants = emptyMap(); recipe = ""; calories = ""; protein = ""; fat = ""
                        f = List(5) { "" }; image = null; busy = false
                    }
                }
            }) { Text("إرسال للموافقة") }
        }
        if (tab == 1) {
            if (products.isEmpty()) item { Text("مفيش منتجات باسمك لسه. أضف منتج، أو اطلب من المدير يربط منتجاتك بحسابك.") }
            else item {
                SouqPicker(products, selected) { selected = it }
                products.find { it.id == selected }?.let { p ->
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${p.text("name")} — ${p.text("price")} ج.م")
                            Field(percent, "نسبة الخصم %") { percent = it }
                            Big("🏷️ إضافة خصم وطلب الموافقة") {
                                val v = percent.toDoubleOrNull()
                                if (v != null && v > 0 && v < 100) send("discount", p.id, p.text("name"), mapOf("discountValue" to v)) { percent = "" }
                                else c.toast("اكتب نسبة صحيحة")
                            }
                            OutlinedButton({ send("delete", p.id, p.text("name"), emptyMap()) }, Modifier.fillMaxWidth()) {
                                Text("🗑️ إزالة المنتج وطلب الموافقة")
                            }
                        }
                    }
                }
            }
        }
        if (tab == 3) item { StoreOrders(uid) }
        if (tab == 4) item { HomeOfferForm(uid, merchant, products) }
        if (tab == 5) item { MerchantStatement(uid) }
        if (tab == 7) item { FridayForm(products) { id, name, price -> send("friday", id, name, mapOf("price" to price)) } }
        if (tab == 6) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("عدد المنتجات: ${products.size} | خلصان: ${products.count { it.text("stock") == "0" }}")
                ProductRows(products, editPrice = false) { p, data -> send("stock", p.id, p.text("name"), data) }
            }
        }
        if (tab == 2) {
            if (requests.isEmpty()) item { Text("مفيش طلبات لسه") }
            items(requests, key = { it.id }) { r ->
                val kind = mapOf("add" to "إضافة", "delete" to "إزالة", "discount" to "خصم", "homeoffer" to "عرض خاص", "friday" to "عرض الجمعة", "stock" to "تعديل مخزون")[r.text("type")]
                val state = mapOf("pending" to "⏳ مستني", "approved" to "✅ مقبول", "rejected" to "❌ مرفوض")[r.text("status")]
                Card(Modifier.fillMaxWidth()) { Text("$kind: ${r.text("productName")} — $state", Modifier.padding(12.dp)) }
            }
        }
    }
}

@Composable
fun CourierScreen(login: () -> Unit) = Gate("delivery", "مندوب", login) { uid, agent, phone ->
    val c = LocalContext.current
    val open = liveDocs("open") { db.collection("orders").whereIn("status", listOf("confirmed", "preparing")) }
        .filter { it.text("deliveryId").isEmpty() }
    val mine = liveDocs("mine$uid") { db.collection("orders").whereEqualTo("deliveryId", uid) }
    val sent = liveDocs("dr$uid") { db.collection("deliveryRequests").whereEqualTo("agentId", uid) }
        .associate { it.text("orderId") to it.text("status") }
    val current = mine.filter { it.text("status") !in listOf("delivered", "cancelled") }
    val done = mine.filter { it.text("status") == "delivered" }
    val cash = done.filter { it.text("pay") != "إنستاباي" }.sumOf { it.num("total") }
    var tab by remember { mutableStateOf(0) }
    fun tag(o: com.google.firebase.firestore.DocumentSnapshot) = "cr_${uid}_${o.id}"
    // اللي اتسلم وعدى عليه يوم بيروح الأرشيف لوحده
    fun gone(o: com.google.firebase.firestore.DocumentSnapshot) = tag(o) in Seen.hidden || o.getBoolean("courierArchived") == true ||
        (o.getTimestamp("createdAt")?.toDate()?.time ?: Long.MAX_VALUE) < System.currentTimeMillis() - 86_400_000L
    val archived = mine.filter { it.text("status") in listOf("delivered", "cancelled", "failed", "returned") && gone(it) }
    val finished = done.filter { !gone(it) }
    val shown = when (tab) { 0 -> open; 1 -> current; 2 -> finished; else -> archived }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Deep)) {
                Column(Modifier.padding(16.dp)) {
                    Text("🛵 أهلاً $agent", color = Color.White, fontSize = 20.sp)
                    Text("المبلغ المحصّل نقدًا: ${"%.2f".format(cash)} ج.م", color = Color.White)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("🔔 متاحة" to open.size, "🚚 معايا" to current.size, "✅ اتسلمت" to finished.size, "🗄️ الأرشيف" to archived.size).forEachIndexed { i, (label, n) ->
                    Card(Modifier.weight(1f).clickable { tab = i }, colors = CardDefaults.cardColors(
                        containerColor = if (tab == i) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$n", fontSize = 24.sp)
                            Text(label, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        if (tab == 2 && finished.isNotEmpty()) item { Big("🗄️ أرشفة كل الطلبات القديمة") { finished.forEach { Seen.hide(c, tag(it)) } } }
        if (shown.isEmpty()) item { Text("مفيش طلبات هنا", Modifier.padding(24.dp)) }
        items(shown, key = { "$tab" + it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(o.text("code"), Modifier.weight(1f))
                        Text("${o.text("total")} ج.م", color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
                    }
                    HorizontalDivider()
                    Text("📍 ${o.text("city")}" + if (tab == 0) "" else " - ${o.text("address")}")
                    Text(if (o.text("pay") == "إنستاباي") "📲 إنستاباي — اتأكد من المدير قبل التسليم" else "💵 حصّل المبلغ عند التسليم")
                    if (tab == 0) {
                        val state = sent[o.id]
                        if (state == null) Big("تقديم طلب توصيل") {
                            db.collection("deliveryRequests").document("${o.id}_$uid").set(mapOf("orderId" to o.id,
                                "orderCode" to o.text("code"), "agentId" to uid, "agentName" to agent, "phone" to phone,
                                "status" to "pending", "createdAt" to FieldValue.serverTimestamp()))
                                .addOnFailureListener { c.toast("تعذر الإرسال: ${it.message}") }
                        } else Text(if (state == "pending") "⏳ مستني موافقة المدير" else "❌ اترفض")
                    } else {
                        Text("👤 ${o.text("name")} | ${o.text("phone")}")
                        if (tab == 2) TextButton({ Seen.hide(c, tag(o)) }) { Text("🗄️ أرشفة") }
                        if (tab == 3) TextButton({ Seen.unhide(c, tag(o)) }) { Text("↩️ رجّعه من الأرشيف") }
                        if (tab == 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton({ c.view("tel:${o.text("phone")}") }, Modifier.weight(1f)) { Text("📞 اتصال") }
                                OutlinedButton({ c.view("geo:0,0?q=" + Uri.encode("${o.text("address")} ${o.text("city")} ${o.text("governorate")}")) },
                                    Modifier.weight(1f)) { Text("🗺️ الخريطة") }
                            }
                            if (o.text("status") != "shipped") Big("🚚 أنا في الطريق") { o.reference.update("status", "shipped") }
                            else Big("✅ تم التسليم") { o.reference.update("status", "delivered") }
                        }
                    }
                }
            }
        }
    }
}

// اختيار القسم ثم المنتج
@Composable
fun SouqPicker(products: List<DocumentSnapshot>, selected: String, pick: (String) -> Unit) {
    var cat by remember { mutableStateOf("") }
    Text("1) اختار القسم")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(cat == "", { cat = ""; pick("") }, { Text("الكل") }, Modifier.padding(2.dp))
        Store.categories.forEach { k -> FilterChip(cat == k.id, { cat = k.id; pick("") }, { Text(k.name) }, Modifier.padding(2.dp)) }
    }
    Text("2) اختار المنتج")
    val ids = Store.categories.filter { it.parent == cat }.map { it.id } + cat
    var q by remember { mutableStateOf("") }
    SouqSearch(q, "ابحث عن منتج") { q = it }
    val list = products.filter { (cat == "" || it.text("categoryId") in ids) && matches(q, it.text("name")) }
    if (list.isEmpty()) Text("مفيش منتجات هنا")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        list.forEach { p -> FilterChip(selected == p.id, { pick(p.id) }, { Text(p.text("name")) }, Modifier.padding(2.dp)) }
    }
}