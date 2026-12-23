@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.ui.Alignment
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import java.util.Date

const val ADMIN = "yhYwjrlNYQWkO4nFvbBmhHS0E1u1"
// جلسة منفصلة للمدير عشان حساب العميل يفضل داخل
private fun staff() = FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).find { it.name == "staff" }
    ?: FirebaseApp.initializeApp(FirebaseApp.getInstance().applicationContext, FirebaseApp.getInstance().options, "staff")

@Composable
fun AdminScreen() {
    val c = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance(staff()) }
    val db = remember { FirebaseFirestore.getInstance(staff()) }
    var ok by remember { mutableStateOf(auth.currentUser?.uid == ADMIN) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    if (!ok) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🔐 دخول المدير")
            Field(email, "البريد الإلكتروني") { email = it }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") },
                visualTransformation = PasswordVisualTransformation())
            Big("دخول") {
                if (email.isNotBlank() && pass.isNotBlank()) auth.signInWithEmailAndPassword(email.trim(), pass).addOnCompleteListener {
                    ok = auth.currentUser?.uid == ADMIN
                    if (!ok) { auth.signOut(); c.toast("الحساب ده مش المدير أو البيانات غلط") }
                }
            }
        }
        return
    }
    val tabs = listOf("الإحصائيات", "الطلبات", "المنتجات", "العملاء", "الإشعارات", "➕ منتج", "الأقسام", "الكوبونات", "الخصومات", "الموافقات", "التقارير", "الانضمام", "طلبات التوصيل", "📢 الإعلانات", "🛵 موافقة المناديب", "💬 المحادثات", "🎨 تصميم المتجر")
    var tab by remember { mutableStateOf(0) }
    var data by remember { mutableStateOf(mapOf<String, List<DocumentSnapshot>>()) }
    DisposableEffect(Unit) {
        val listeners = listOf("orders", "products", "customers", "categories", "coupons", "requests", "staff", "deliveryRequests", "couriers", "chats").map { name ->
            db.collection(name).addSnapshotListener { s, _ -> if (s != null) data = data + (name to s.documents) }
        }
        onDispose { listeners.forEach { it.remove() } }
    }
    val orders = data["orders"].orEmpty().sortedByDescending { it.text("code") }
    val products = data["products"].orEmpty()
    val customers = data["customers"].orEmpty()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر الحفظ: ${e.message}")
    fun notice(uid: String, t: String, b: String) = db.collection("notifications").add(mapOf(
        "userId" to uid, "title" to t, "body" to b, "read" to false, "from" to "admin",
        "date" to java.text.DateFormat.getDateTimeInstance().format(Date()), "createdAt" to FieldValue.serverTimestamp()))

    fun pending(name: String) = data[name].orEmpty().filter { it.text("status") == "pending" }
    val waiting = mapOf(1 to pending("orders").size, 9 to pending("requests").size,
        11 to pending("staff").size,
        14 to pending("couriers").size + data["orders"].orEmpty().count { it.text("claimId").isNotEmpty() && it.text("courierId").isEmpty() },
        15 to data["chats"].orEmpty().groupBy { it.text("userId") }.values.count { thread -> lastMessage(thread).text("from") == "customer" })

    Column {
        if (waiting.values.sum() > 0) Text("🔔 عندك ${waiting.values.sum()} حاجة مستنية موافقتك",
            Modifier.padding(10.dp), color = MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            tabs.forEachIndexed { i, t ->
                if (i == 12) return@forEachIndexed
                val n = waiting[i] ?: 0
                FilterChip(tab == i, { tab = i }, { Text(if (n > 0) "$t ($n)" else t) }, Modifier.padding(4.dp))
            }
        }
        if (tab == 16) SouqDesign(auth, db)
        else if (tab == 14) CourierAdmin()
        else if (tab == 15) ManagerChats(db)
        else LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                5 -> item { AddProduct(auth, db) }
                6 -> item { SouqCategories(auth, db) }
                7 -> {
                    item {
                        Field(title, "كود الكوبون") { title = it }
                        Field(body, "نسبة الخصم %") { body = it }
                        Big("إنشاء الكوبون") {
                            val v = body.toDoubleOrNull()
                            if (title.isNotBlank() && v != null && v > 0 && v <= 100)
                                db.collection("coupons").add(mapOf("code" to title.trim().uppercase(), "type" to "percentage", "value" to v,
                                    "minOrder" to 0, "maxUses" to 0, "usedCount" to 0, "active" to true, "createdAt" to FieldValue.serverTimestamp()))
                                    .addOnSuccessListener { title = ""; body = ""; c.toast("اتعمل") }.addOnFailureListener(::fail)
                            else c.toast("اكتب الكود ونسبة من 1 إلى 100")
                        }
                    }
                    items(data["coupons"].orEmpty(), key = { it.id }) { Toggle(it, "${it.text("code")} — ${it.text("value")}", ::fail) }
                }
                8 -> item {
                    var selected by remember { mutableStateOf("") }
                    var percent by remember { mutableStateOf("") }
                    SouqPicker(products, selected) { selected = it }
                    products.find { it.id == selected }?.let { p ->
                        val on = p.getBoolean("discountActive") == true
                        Text("${p.text("name")} — ${p.text("price")} ج.م" + if (on) " (خصم ${p.text("discountValue")}%)" else "")
                        Field(percent, "نسبة الخصم %") { percent = it }
                        Big("تفعيل الخصم") {
                            val v = percent.toDoubleOrNull()
                            if (v != null && v > 0 && v < 100) p.reference.update(mapOf("discountActive" to true, "discountType" to "percentage",
                                "discountValue" to v, "discountStartAt" to null, "discountEndAt" to null))
                                .addOnSuccessListener { percent = ""; c.toast("اتفعل") }.addOnFailureListener(::fail)
                            else c.toast("اكتب نسبة صحيحة")
                        }
                        OutlinedButton({ p.reference.update("discountActive", false).addOnFailureListener(::fail) },
                            Modifier.fillMaxWidth()) { Text("إيقاف الخصم") }
                    }
                }
                9 -> {
                    val pending = data["requests"].orEmpty().filter { it.text("status") == "pending" }
                    if (pending.isEmpty()) item { Text("لا توجد طلبات") }
                    items(pending, key = { it.id }) { Request(it, auth, db) }
                }
                11 -> {
                    val list = data["staff"].orEmpty().sortedBy { it.text("status") != "pending" }
                    if (list.isEmpty()) item { Text("لا توجد طلبات انضمام") }
                    items(list, key = { it.id }) { s ->
                        val kind = if (s.text("role") == "merchant") "تاجر" else "مندوب"
                        val state = mapOf("pending" to "مستني", "approved" to "مقبول", "rejected" to "مرفوض")[s.text("status")]
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("$kind: ${s.text("name")} — $state")
                                Text("${s.text("phone")} | ${s.text("email")}")
                                Row {
                                    listOf("approved" to "موافقة", "rejected" to "رفض / إيقاف").forEach { (st, label) ->
                                        TextButton({
                                            s.reference.update("status", st).addOnSuccessListener {
                                                notice(s.id, "طلب الانضمام", if (st == "approved") "تمت الموافقة على حسابك" else "تم رفض أو إيقاف حسابك")
                                            }.addOnFailureListener(::fail)
                                        }) { Text(label) }
                                    }
                                }
                            }
                        }
                    }
                }
                12 -> {
                    val list = pending("deliveryRequests")
                    if (list.isEmpty()) item { Text("لا توجد طلبات توصيل") }
                    items(list, key = { it.id }) { r ->
                        fun decide(ok: Boolean) {
                            val order = db.collection("orders").document(r.text("orderId"))
                            db.runTransaction { tx ->
                                val o = tx.get(order)
                                val free = o.getString("deliveryId").isNullOrEmpty() &&
                                    o.getString("status") in listOf("confirmed", "preparing")
                                val give = ok && free
                                if (give) tx.update(order, mapOf("deliveryId" to r.text("agentId"), "deliveryName" to r.text("agentName")))
                                tx.update(r.reference, "status", if (give) "approved" else "rejected")
                                give
                            }.addOnSuccessListener { give ->
                                notice(r.text("agentId"), "طلب التوصيل ${r.text("orderCode")}",
                                    if (give) "المدير وافق، الطلب بقى معاك" else "الطلب مش متاح ليك")
                                if (ok && !give) c.toast("الطلب اتاخد أو حالته اتغيرت")
                            }.addOnFailureListener(::fail)
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("طلب ${r.text("orderCode")}")
                                Text("المندوب: ${r.text("agentName")} — ${r.text("phone")}")
                                Row {
                                    TextButton({ decide(true) }) { Text("موافقة") }
                                    TextButton({ decide(false) }) { Text("رفض") }
                                }
                            }
                        }
                    }
                }
                13 -> item { SouqAdsAdmin(auth, db) }
                10 -> item {
                    val sold = mutableMapOf<String, Int>()
                    orders.filter { it.text("status") !in listOf("cancelled", "returned") }.forEach { o ->
                        (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                            val name = "${it["name"]}"
                            sold[name] = (sold[name] ?: 0) + ((it["qty"] as? Number)?.toInt() ?: 1)
                        }
                    }
                    Text("الأكثر مبيعًا")
                    sold.entries.sortedByDescending { it.value }.take(10).forEach { Text("${it.key} × ${it.value}") }
                }
                0 -> item {
                    val valid = orders.filter { it.text("status") !in listOf("cancelled", "returned") }
                    listOf("المنتجات" to products.size, "الطلبات" to orders.size, "العملاء" to customers.size,
                        "طلبات جديدة" to orders.count { it.text("status") == "pending" },
                        "إجمالي المبيعات (ج.م)" to valid.sumOf { it.num("total") },
                        "مخزون منخفض" to products.count { it.num("stock") <= 5 }).forEach { (k, v) ->
                        ListItem(headlineContent = { Text(k) }, trailingContent = { Text("$v") })
                    }
                }
                1 -> items(orders, key = { it.id }) { o ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${o.text("code")} — ${o.text("total")} ج.م")
                            Text("${o.text("name")} | ${o.text("phone")}")
                            Text("${o.text("city")} - ${o.text("address")}")
                            Text("الدفع: ${o.text("pay")}" + if (o.text("payRef").isNotEmpty()) " — عملية: ${o.text("payRef")} (راجع وصول الفلوس)" else "")
                            if (o.text("deliveryName").isNotEmpty()) Text("🛵 المندوب: ${o.text("deliveryName")}")
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("pending" to "جديد", "confirmed" to "تأكيد", "preparing" to "تجهيز",
                                    "shipped" to "للتوصيل", "delivered" to "تسليم", "cancelled" to "إلغاء").forEach { (st, label) ->
                                    FilterChip(o.text("status") == st, {
                                        o.reference.update("status", st).addOnSuccessListener {
                                            notice(o.text("userId"), "تحديث حالة طلبك", "طلبك ${o.text("code")}: $label")
                                        }.addOnFailureListener(::fail)
                                    }, { Text(label) }, Modifier.padding(2.dp))
                                }
                            }
                        }
                    }
                }
                2 -> items(products, key = { it.id }) { p ->
                    var open by remember { mutableStateOf(false) }
                    var confirm by remember { mutableStateOf(false) }
                    val keys = listOf("name" to "الاسم", "price" to "السعر", "stock" to "الكمية المتوفرة",
                        "description" to "الوصف", "specs" to "المواصفات (كل ميزة في سطر)")
                    var edit by remember(open) { mutableStateOf(keys.map { p.text(it.first) }) }
                    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("حذف ${p.text("name")}؟") },
                        confirmButton = { TextButton({ confirm = false; p.reference.delete().addOnFailureListener(::fail) }) { Text("حذف") } },
                        dismissButton = { TextButton({ confirm = false }) { Text("رجوع") } })
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(p.text("name"))
                            Text("التاجر المسؤول:")
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                data["staff"].orEmpty().filter { it.text("role") == "merchant" && it.text("status") == "approved" }.forEach { s ->
                                    FilterChip(p.text("merchantId") == s.id, {
                                        p.reference.update("merchantId", s.id).addOnFailureListener(::fail)
                                    }, { Text(s.text("name")) }, Modifier.padding(2.dp))
                                }
                            }
                            Text("الكمية: ${p.text("stock")} | السعر: ${p.text("price")} ج.م")
                            Text("تقييم المدير:")
                            Row {
                                (1..5).forEach { s ->
                                    TextButton({ p.reference.update("rating", s).addOnFailureListener(::fail) },
                                        Modifier.weight(1f)) { Text(if (s <= p.num("rating")) "★" else "☆", color = Gold) }
                                }
                            }
                            if (open) {
                                keys.forEachIndexed { i, k -> Field(edit[i], k.second) { v -> edit = edit.toMutableList().also { it[i] = v } } }
                                Big("حفظ التعديلات") {
                                    val price = edit[1].toDoubleOrNull()
                                    val stock = edit[2].toIntOrNull()
                                    if (edit[0].isBlank() || price == null || stock == null) c.toast("راجع الاسم والسعر والكمية")
                                    else p.reference.update(mapOf("name" to edit[0].trim(), "price" to price, "stock" to stock,
                                        "description" to edit[3], "specs" to edit[4]))
                                        .addOnSuccessListener { open = false; c.toast("اتحفظ") }.addOnFailureListener(::fail)
                                }
                            }
                            Row {
                                TextButton({ open = !open }) { Text(if (open) "إغلاق" else "تعديل") }
                                TextButton({ confirm = true }) { Text("حذف") }
                                val active = p.getBoolean("active") == true
                                TextButton({ p.reference.update("active", !active).addOnFailureListener(::fail) }) {
                                    Text(if (active) "إخفاء المنتج" else "إظهار المنتج")
                                }
                            }
                        }
                    }
                }
                3 -> items(customers, key = { it.id }) { u ->
                    ListItem(headlineContent = { Text(u.text("name")) },
                        supportingContent = { Text("${u.text("email")} ${u.text("phone")}") })
                }
                4 -> item {
                    var message by remember { mutableStateOf(false) }
                    Row {
                        FilterChip(!message, { message = false }, { Text("إشعار") }, Modifier.padding(4.dp))
                        FilterChip(message, { message = true }, { Text("رسالة") }, Modifier.padding(4.dp))
                    }
                    Field(title, "العنوان") { title = it }
                    Field(body, "نص الإشعار") { body = it }
                    Big("إرسال لكل العملاء") {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            customers.forEach {
                                db.collection(if (message) "messages" else "notifications").add(mapOf(
                                    "userId" to it.id, "title" to title, "body" to body, "read" to false, "from" to "admin",
                                    "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                                    "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
                            }
                            c.toast("اتبعت لـ ${customers.size} عميل"); title = ""; body = ""
                        }
                    }
                }
            }
            item { OutlinedButton({ auth.signOut(); ok = false }, Modifier.fillMaxWidth()) { Text("خروج المدير") } }
        }
    }
}

private fun upload(bytes: ByteArray, type: String, token: String): String {
    val line = "----souq"
    val con = java.net.URL("https://fhvxsccyabyhkrdhucaw.supabase.co/functions/v1/admin-image-upload")
        .openConnection() as java.net.HttpURLConnection
    con.doOutput = true
    con.requestMethod = "POST"
    con.setRequestProperty("apikey", "sb_publishable_FSoDVqOi6FdxlPsvhFKBRw_6XKPU8Sa")
    con.setRequestProperty("Authorization", "Bearer $token")
    con.setRequestProperty("Content-Type", "multipart/form-data; boundary=$line")
    con.outputStream.use {
        it.write("--$line\r\nContent-Disposition: form-data; name=\"file\"; filename=\"p.${type.substringAfter('/')}\"\r\nContent-Type: $type\r\n\r\n".toByteArray())
        it.write(bytes)
        it.write("\r\n--$line--\r\n".toByteArray())
    }
    if (con.responseCode !in 200..299) error("فشل رفع الصورة (${con.responseCode})")
    return org.json.JSONObject(con.inputStream.bufferedReader().readText()).getString("url")
}

@Composable
private fun AddProduct(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var f by remember { mutableStateOf(List(5) { "" }) }
    var category by remember { mutableStateOf<Category?>(null) }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("اسم المنتج", "السعر", "الكمية", "الوصف", "المواصفات (كل ميزة في سطر)").forEachIndexed { i, l ->
            Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
        }
        Text("القسم: ${category?.name ?: "اختر"}")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Store.categories.forEach { k -> FilterChip(category?.id == k.id, { category = k }, { Text(k.name) }, Modifier.padding(2.dp)) }
        }
        Big(if (image == null) "📷 اختيار صورة من الموبايل" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        image?.let { coil.compose.AsyncImage(it, null, Modifier.fillMaxWidth().height(160.dp)) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val price = f[1].toDoubleOrNull()
            val stock = f[2].toIntOrNull()
            val uri = image
            val cat = category
            if (f[0].isBlank() || price == null || stock == null || uri == null || cat == null) c.toast("كمّل البيانات والصورة")
            else {
                busy = true
                auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                    scope.launch {
                        try {
                            val url = withContext(Dispatchers.IO) {
                                upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                    c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                            }
                            db.collection("products").add(mapOf("name" to f[0].trim(), "price" to price, "stock" to stock,
                                "description" to f[3], "specs" to f[4], "categoryId" to cat.id, "categoryName" to cat.name,
                                "image" to url, "imageUrl" to url, "active" to true, "showOnHome" to true,
                                "discountActive" to false, "createdAt" to FieldValue.serverTimestamp())).addOnSuccessListener {
                                c.toast("اتضاف المنتج"); f = List(5) { "" }; image = null; busy = false
                            }.addOnFailureListener { busy = false; c.toast("تعذر الحفظ: ${it.message}") }
                        } catch (e: Exception) { busy = false; c.toast(e.message ?: "تعذر الرفع") }
                    }
                }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
            }
        }) { Text(if (busy) "جاري الحفظ..." else "حفظ المنتج") }
    }
}

@Composable
private fun Toggle(d: DocumentSnapshot, label: String, fail: (Exception) -> Unit) {
    val on = d.getBoolean("active") == true
    ListItem(headlineContent = { Text(label) }, trailingContent = {
        Switch(on, { d.reference.update("active", it).addOnFailureListener { e -> fail(e) } })
    })
}

@Composable
private fun Request(r: DocumentSnapshot, auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val d = r.get("data") as? Map<*, *> ?: emptyMap<Any, Any>()
    val type = r.text("type")
    fun failed(e: Exception) { busy = false; c.toast("تعذر التنفيذ: ${e.message}") }
    fun commit(ok: Boolean, url: String) {
        db.runTransaction { tx ->
            if (tx.get(r.reference).getString("status") == "pending") {
                val products = db.collection("products")
                if (ok && type == "add") tx.set(products.document(), mapOf("name" to d["name"], "price" to d["price"],
                    "stock" to d["stock"], "categoryId" to d["categoryId"], "categoryName" to d["categoryName"],
                    "description" to d["description"], "specs" to (d["specs"] ?: ""), "merchantId" to r.text("merchantId"), "image" to url, "imageUrl" to url, "active" to true,
                    "discountActive" to false, "createdAt" to FieldValue.serverTimestamp()))
                if (ok && type == "delete") tx.delete(products.document(r.text("productId")))
                if (ok && type == "discount") tx.update(products.document(r.text("productId")), mapOf("discountActive" to true,
                    "discountType" to "percentage", "discountValue" to d["discountValue"], "discountStartAt" to null, "discountEndAt" to null))
                tx.update(r.reference, mapOf("status" to if (ok) "approved" else "rejected",
                    "decidedAt" to FieldValue.serverTimestamp(), "data.imageData" to ""))
            }
            true
        }.addOnSuccessListener {
            if (r.text("merchantId").isNotEmpty()) db.collection("notifications").add(mapOf(
                "userId" to r.text("merchantId"), "title" to if (ok) "تمت الموافقة" else "تم الرفض",
                "body" to r.text("productName"), "read" to false, "from" to "admin",
                "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                "createdAt" to FieldValue.serverTimestamp()))
        }.addOnFailureListener { failed(it) }
    }
    fun approve() {
        busy = true
        val img = d["imageData"]?.toString().orEmpty()
        if (type != "add" || img.isEmpty()) return commit(true, d["image"]?.toString().orEmpty())
        auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
            scope.launch {
                try {
                    val url = withContext(Dispatchers.IO) {
                        upload(android.util.Base64.decode(img.substringAfter(","), android.util.Base64.DEFAULT), "image/jpeg", t.token!!)
                    }
                    commit(true, url)
                } catch (e: Exception) { failed(e) }
            }
        }.addOnFailureListener { failed(it) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            val kind = mapOf("add" to "إضافة منتج", "delete" to "إلغاء منتج", "discount" to "خصم")[type]
            Text("$kind: ${r.text("productName")}")
            Text("التاجر: ${r.text("merchantName")}")
            if (type == "add") Text("السعر: ${d["price"]} | الكمية: ${d["stock"]}")
            if (type == "discount") Text("الخصم: ${d["discountValue"]}%")
            Row {
                TextButton({ approve() }, enabled = !busy) { Text("موافقة") }
                TextButton({ commit(false, "") }, enabled = !busy) { Text("رفض") }
            }
        }
    }
}

@Composable
private fun SouqCategories(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val l = db.collection("categories").addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    var name by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var target by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun send(uri: android.net.Uri, save: (String) -> Unit) {
        busy = true
        auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
            scope.launch {
                try {
                    val url = withContext(Dispatchers.IO) {
                        upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                            c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                    }
                    save(url)
                } catch (e: Exception) { c.toast(e.message ?: "تعذر رفع الصورة") }
                busy = false
            }
        }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
    }
    val pickNew = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    val pickOld = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val d = target
        if (uri != null && d != null) send(uri) { url -> d.reference.update("image", url).addOnSuccessListener { c.toast("اتغيرت الصورة") } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(name, "اسم القسم الجديد") { name = it }
        Big(if (image == null) "📷 صورة القسم من الموبايل" else "✅ تم اختيار الصورة") { pickNew.launch("image/*") }
        image?.let { coil.compose.AsyncImage(it, null, Modifier.fillMaxWidth().height(140.dp)) }
        Big(if (busy) "جاري الرفع..." else "➕ إضافة القسم") {
            val uri = image
            if (busy) return@Big
            if (name.isBlank() || uri == null) c.toast("اكتب الاسم واختار صورة")
            else send(uri) { url ->
                db.collection("categories").add(mapOf("name" to name.trim(), "icon" to "🛍️", "image" to url,
                    "parentId" to "", "order" to 0, "active" to true, "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { name = ""; image = null; c.toast("اتضاف") }
                    .addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
            }
        }
        list.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    if (d.text("image").isNotEmpty()) coil.compose.AsyncImage(d.text("image"), null, Modifier.fillMaxWidth().height(100.dp))
                    Toggle(d, d.text("name")) { c.toast("تعذر الحفظ: ${it.message}") }
                    TextButton({ target = d; pickOld.launch("image/*") }, enabled = !busy) { Text("📷 تغيير الصورة") }
                }
            }
        }
    }
}

@Composable
private fun SouqAdsAdmin(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(title, "عنوان العرض") { title = it }
        Field(hours, "مدة العرض بالساعات (مثلاً 24)") { hours = it }
        Big(if (image == null) "📷 صورة الإعلان" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        image?.let { coil.compose.AsyncImage(it, null, Modifier.fillMaxWidth().height(160.dp)) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val h = hours.toLongOrNull()
            val uri = image
            if (title.isBlank() || h == null || h <= 0 || h > 8760 || uri == null) c.toast("كمّل العنوان والمدة والصورة")
            else {
                busy = true
                auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                    scope.launch {
                        try {
                            val url = withContext(Dispatchers.IO) {
                                upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                    c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                            }
                            db.collection("ads").add(mapOf("title" to title.trim(), "image" to url, "active" to true,
                                "endAt" to com.google.firebase.Timestamp(Date(System.currentTimeMillis() + h * 3600000)),
                                "createdAt" to FieldValue.serverTimestamp()))
                                .addOnSuccessListener { title = ""; hours = ""; image = null; busy = false; c.toast("الإعلان نزل") }
                                .addOnFailureListener { busy = false; c.toast("تعذر الحفظ: ${it.message}") }
                        } catch (e: Exception) { busy = false; c.toast(e.message ?: "تعذر الرفع") }
                    }
                }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
            }
        }) { Text(if (busy) "جاري النشر..." else "📢 نشر الإعلان") }
        list.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    val end = d.getTimestamp("endAt")?.toDate()
                    Text(d.text("title"))
                    Text(if (end != null && end.after(Date())) "ينتهي: ${java.text.DateFormat.getDateTimeInstance().format(end)}" else "انتهى")
                    TextButton({ d.reference.delete().addOnFailureListener { c.toast("تعذر الحذف") } }) { Text("حذف") }
                }
            }
        }
    }
}
@Composable
private fun SouqDesign(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val doc = db.collection("settings").document("store")
    var name by remember(Config.name) { mutableStateOf(Config.name) }
    var phone by remember(Config.phone) { mutableStateOf(Config.phone) }
    var whatsapp by remember(Config.whatsapp) { mutableStateOf(Config.whatsapp) }
    var landline by remember(Config.landline) { mutableStateOf(Config.landline) }
    var about by remember(Config.about) { mutableStateOf(Config.about) }
    var busy by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("logo") }
    fun save(values: Map<String, Any>) {
        doc.set(values, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                scope.launch {
                    try {
                        val url = withContext(Dispatchers.IO) {
                            upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                        }
                        save(if (target == "logo") mapOf("logo" to url) else mapOf("slides" to Config.slides + url))
                    } catch (e: Exception) { c.toast(e.message ?: "تعذر رفع الصورة") }
                    busy = false
                }
            }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (busy) Text("جاري رفع الصورة...")
        Field(name, "اسم المتجر") { name = it }
        Field(phone, "رقم خدمة العملاء") { phone = it }
        Field(whatsapp, "رقم الواتساب") { whatsapp = it }
        Field(landline, "التليفون الأرضي") { landline = it }
        Field(about, "كلام «عن المتجر»") { about = it }
        Big("💾 حفظ النصوص") {
            save(mapOf("name" to name.trim(), "phone" to phone.trim(), "whatsapp" to whatsapp.trim(),
                "landline" to landline.trim(), "about" to about.trim()))
        }
        Text("لون المتجر")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("أخضر" to "006B4F", "أسود" to "111111", "أزرق" to "0D47A1", "أحمر" to "B71C1C", "بنفسجي" to "4A148C")
                .forEach { (label, hex) -> FilterChip(false, { save(mapOf("color" to hex)) }, { Text(label) }, Modifier.padding(3.dp)) }
        }
        Big("🖼️ تغيير الشعار") { target = "logo"; pick.launch("image/*") }
        Text("صور البانر الرئيسي (${Config.slides.size})")
        Big("➕ إضافة صورة للبانر") { target = "slide"; pick.launch("image/*") }
        Config.slides.forEach { url ->
            coil.compose.AsyncImage(url, null, Modifier.fillMaxWidth().height(110.dp))
            TextButton({ save(mapOf("slides" to Config.slides - url)) }) { Text("حذف الصورة") }
        }
        Text("ترتيب وإظهار أقسام الرئيسية")
        val labels = mapOf("ads" to "📢 الإعلانات", "offers" to "🔥 العروض", "banner" to "🖼️ البانر", "food" to "🍽️ المأكولات")
        Config.order.forEachIndexed { i, key ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(labels[key] ?: key, Modifier.weight(1f))
                TextButton({
                    val list = Config.order.toMutableList()
                    java.util.Collections.swap(list, i, i - 1)
                    save(mapOf("order" to list))
                }, enabled = i > 0) { Text("▲") }
                Switch(key !in Config.hidden, { show -> save(mapOf("hidden" to if (show) Config.hidden - key else Config.hidden + key)) })
            }
        }
    }
}