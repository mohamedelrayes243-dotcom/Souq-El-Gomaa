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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val muted = if (collection == "messages") Prefs.muteMessages else Prefs.muteAlerts
    DisposableEffect(uid) {
        val l = if (uid == null) null else db.collection(collection).whereEqualTo("userId", uid)
            .addSnapshotListener { s, _ -> if (s != null) n = s.documents.count { it.getBoolean("read") != true } }
        onDispose { l?.remove() }
    }
    return if (muted) 0 else n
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
    var couriers by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val k = store.collection("couriers").addSnapshotListener { s, _ -> if (s != null) couriers = s.documents }
        val a = store.collection("orders").addSnapshotListener { s, _ -> if (s != null) orders = s.documents.sortedByDescending { it.text("code") } }
        val b = store.collection("customers").addSnapshotListener { s, _ -> if (s != null) customers = s.documents }
        onDispose { a.remove(); b.remove(); k.remove() }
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
                            AssignCourier(o, couriers)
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

@Composable
fun AdminScreen() {
    val c = LocalContext.current
    val app = remember { staffApp() }
    val auth = remember { FirebaseAuth.getInstance(app) }
    val db = remember { FirebaseFirestore.getInstance(app) }
    var ok by remember { mutableStateOf(auth.currentUser?.uid == ADMIN_ID) }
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
                    ok = auth.currentUser?.uid == ADMIN_ID
                    if (!ok) { auth.signOut(); c.toast("بيانات المدير غلط") }
                }
            }
        }
        return
    }
    var data by remember { mutableStateOf(mapOf<String, List<DocumentSnapshot>>()) }
    DisposableEffect(Unit) {
        val listeners = listOf("products", "orders", "customers", "staff", "couriers", "requests").map { n ->
            db.collection(n).addSnapshotListener { s, _ -> if (s != null) data = data + (n to s.documents) }
        }
        onDispose { listeners.forEach { it.remove() } }
    }
    val products = data["products"].orEmpty()
    val orders = data["orders"].orEmpty().sortedByDescending { it.text("code") }
    val customers = data["customers"].orEmpty()
    val requests = data["requests"].orEmpty().filter { it.text("status") == "pending" }
    var tab by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    fun notice(to: String, t: String, b: String) {
        if (to.isNotEmpty()) db.collection("notifications").add(mapOf("userId" to to, "title" to t, "body" to b,
            "read" to false, "from" to "admin", "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("الرئيسية", "الطلبات", "المنتجات", "العملاء", "الإشعارات", "إضافة منتج", "طلبات التجار",
                "الأقسام", "الخصومات", "الإعلانات", "التصميم", "التجار والمناديب", "الشات", "الأكثر مبيعًا", "المطاعم", "الحسابات").forEachIndexed { i, t ->
                FilterChip(tab == i, { tab = i }, { Text(t) }, Modifier.padding(4.dp))
            }
        }
        if (tab == 10) Box(Modifier.weight(1f)) { SouqDesign(auth, db) }
        else if (tab == 12) Box(Modifier.weight(1f)) { ManagerChats(db) }
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                0 -> item {
                    val valid = orders.filter { it.text("status") !in listOf("cancelled", "returned") }
                    listOf("المنتجات" to products.size, "الطلبات" to orders.size, "العملاء" to customers.size,
                        "طلبات جديدة" to orders.count { it.text("status") == "pending" },
                        "إجمالي المبيعات (ج.م)" to valid.sumOf { it.num("total") },
                        "مخزون منخفض" to products.count { it.num("stock") <= 5 }).forEach { (k, v) ->
                        ListItem(headlineContent = { Text(k) }, trailingContent = { Text("$v") })
                    }
                }
                1 -> items(orders.filter { it.getBoolean("archived") != true }, key = { it.id }) { o ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${o.text("code")} — ${o.text("total")} ج.م")
                            Text("${o.text("name")} | ${o.text("phone")}")
                            Text("${o.text("city")} - ${o.text("address")}")
                            Text("الدفع: ${o.text("pay")}" + if (o.text("payRef").isNotEmpty()) " — عملية: ${o.text("payRef")} (راجع وصول الفلوس)" else "")
                            if (o.text("deliveryName").isNotEmpty()) Text("🛵 المندوب: ${o.text("deliveryName")}")
                            Proof(o.text("transferRef"))
                            AssignCourier(o, data["couriers"].orEmpty())
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("pending" to "جديد", "confirmed" to "تأكيد", "preparing" to "تجهيز", "ready" to "جاهز",
                                    "shipped" to "للتوصيل", "delivered" to "تسليم", "cancelled" to "إلغاء").forEach { (st, label) ->
                                    FilterChip(o.text("status") == st, {
                                        o.reference.update("status", st).addOnSuccessListener {
                                            notice(o.text("userId"), "تحديث حالة طلبك", "طلبك ${o.text("code")}: $label")
                                        }.addOnFailureListener(::fail)
                                    }, { Text(label) }, Modifier.padding(2.dp))
                                }
                            }
                            ConfirmButton("🗑️ مسح الطلب من القائمة", "تمسح الطلب ${o.text("code")} من قائمتك؟") {
                                o.reference.update("archived", true).addOnFailureListener(::fail)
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
                3 -> item { ManagerCustomers(customers, data["staff"].orEmpty(), data["couriers"].orEmpty(), orders) }
                4 -> item {
                    var message by remember { mutableStateOf(false) }
                    var one by remember { mutableStateOf("") }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        FilterChip(one.isEmpty(), { one = "" }, { Text("👥 الجميع") }, Modifier.padding(3.dp))
                        customers.forEach { u ->
                            FilterChip(one == u.id, { one = u.id }, { Text(u.text("name").ifEmpty { u.text("email") }) }, Modifier.padding(3.dp))
                        }
                    }
                    Row {
                        FilterChip(!message, { message = false }, { Text("إشعار") }, Modifier.padding(4.dp))
                        FilterChip(message, { message = true }, { Text("رسالة") }, Modifier.padding(4.dp))
                    }
                    Field(title, "العنوان") { title = it }
                    Field(body, "نص الإشعار") { body = it }
                    Big(if (one.isEmpty()) "إرسال لكل العملاء" else "إرسال للعميل المختار") {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            customers.filter { one.isEmpty() || it.id == one }.forEach {
                                db.collection(if (message) "messages" else "notifications").add(mapOf(
                                    "userId" to it.id, "title" to title, "body" to body, "read" to false, "from" to "admin",
                                    "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                                    "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
                            }
                            c.toast("اتبعت"); title = ""; body = ""
                        }
                    }
                }
                5 -> item { AddProduct(auth, db) }
                6 -> items(requests, key = { it.id }) { r ->
                    if (r.text("type") == "homeoffer") HomeOfferRequest(r, auth, db) else Request(r, auth, db) }
                15 -> item { AccountingAdmin(db) }
                7 -> item { SouqCategories(auth, db) }
                14 -> item { Column { RestaurantOwners(db); AdminRestaurants(auth, db) } }
                8 -> item { ManagerDiscounts(products) }
                9 -> item { ManagerAds(auth, db) }
                11 -> item {
                    ManagerJoin(data["staff"].orEmpty()) { s, st -> s.reference.update("status", st).addOnFailureListener(::fail) }
                    CreateCourier()
                    CourierTable(data["couriers"].orEmpty(), orders, ::fail)
                    CourierAreas(data["couriers"].orEmpty())
                }
                13 -> item {
                    val sold = mutableMapOf<String, Int>()
                    orders.filter { it.text("status") !in listOf("cancelled", "returned") }.forEach { o ->
                        (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                            val name = it["name"].toString()
                            sold[name] = (sold[name] ?: 0) + (it["qty"]?.toString()?.toIntOrNull() ?: 1)
                        }
                    }
                    Text("الأكثر مبيعًا")
                    sold.entries.sortedByDescending { it.value }.take(10).forEach { Text("${it.key} × ${it.value}") }
                }
            }
            item { OutlinedButton({ auth.signOut(); ok = false }, Modifier.fillMaxWidth()) { Text("خروج المدير") } }
        }
    }
}

fun upload(bytes: ByteArray, type: String, token: String): String {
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
                    "description" to d["description"], "specs" to (d["specs"] ?: ""), "merchantId" to r.text("merchantId"), "restaurantId" to (d["restaurantId"] ?: ""), "image" to url, "imageUrl" to url, "active" to true,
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
            Text("🆕 $kind", color = Color(0xFFD32F2F), style = MaterialTheme.typography.titleMedium)
            Text(r.text("productName"), style = MaterialTheme.typography.titleLarge)
            val preview = remember(r.id) { d["imageData"]?.toString().orEmpty().takeIf { it.isNotEmpty() }
                ?.let { android.util.Base64.decode(it.substringAfter(","), android.util.Base64.DEFAULT) } }
            if (preview != null) coil.compose.AsyncImage(preview, null, Modifier.fillMaxWidth().height(150.dp))
            Text("التاجر: ${r.text("merchantName")}")
            if (type == "add") Text("السعر: ${d["price"]} | الكمية: ${d["stock"]}")
            if (type == "discount") Text("الخصم: ${d["discountValue"]}%")
            Row {
                Button({ approve() }, Modifier.weight(1f).padding(4.dp), enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))) { Text("✔ موافقة") }
                Button({ commit(false, "") }, Modifier.weight(1f).padding(4.dp), enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))) { Text("✖ رفض") }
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
        list.sortedBy { it.num("order") }.forEach { d ->
          key(d.id) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    if (d.text("image").isNotEmpty()) coil.compose.AsyncImage(d.text("image"), null, Modifier.fillMaxWidth().height(100.dp))
                    Toggle(d, d.text("name")) { c.toast("تعذر الحفظ: ${it.message}") }
                    TextButton({ target = d; pickOld.launch("image/*") }, enabled = !busy) { Text("📷 تغيير الصورة") }
                    var rename by remember(d.id) { mutableStateOf(d.text("name")) }
                    Field(rename, "اسم القسم") { rename = it }
                    Row {
                        TextButton({ if (rename.isNotBlank()) d.reference.update("name", rename.trim()).addOnSuccessListener { c.toast("اتغير الاسم") } }) { Text("حفظ الاسم") }
                        TextButton({ d.reference.update("image", "") }) { Text("إزالة الصورة") }
                    }
                    val ordered = list.sortedBy { it.num("order") }
                    fun move(step: Int) {
                        val from = ordered.indexOfFirst { it.id == d.id }
                        val to = from + step
                        if (from < 0 || to !in ordered.indices) return
                        val next = ordered.toMutableList().also { it.add(to, it.removeAt(from)) }
                        val batch = db.batch()
                        next.forEachIndexed { i, x -> batch.update(x.reference, "order", i) }
                        batch.commit().addOnFailureListener { c.toast("تعذر الترتيب") }
                    }
                    Row { TextButton({ move(-1) }) { Text("⬆️ لفوق") }; TextButton({ move(1) }) { Text("⬇️ لتحت") } }
                    ConfirmButton("🗑️ حذف القسم", "تحذف قسم ${d.text("name")}؟ منتجاته هتفضل موجودة من غير قسم.") {
                        d.reference.delete().addOnFailureListener { c.toast("تعذر الحذف: ${it.message}") }
                    }
                }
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
                        save(when (target) {
                            "logo" -> mapOf("logo" to url)
                            "food" -> mapOf("texts" to mapOf("foodImage" to url))
                            else -> mapOf("slides" to Config.slides + url)
                        })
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
        Big("🍽️ تغيير صورة المأكولات") { target = "food"; pick.launch("image/*") }
        DesignMenus(::save)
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
} erChip(one == u.id, { one = u.id }, { Text(u.text("name").ifEmpty { u.text("email") }) }, Modifier.padding(3.dp))
                        }
                    }
                    Row {
                        FilterChip(!message, { message = false }, { Text("إشعار") }, Modifier.padding(4.dp))
                        FilterChip(message, { message = true }, { Text("رسالة") }, Modifier.padding(4.dp))
                    }
                    Field(title, "العنوان") { title = it }
                    Field(body, "نص الإشعار") { body = it }
                    Big(if (one.isEmpty()) "إرسال لكل العملاء" else "إرسال للعميل المختار") {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            customers.filter { one.isEmpty() || it.id == one }.forEach {
                                db.collection(if (message) "messages" else "notifications").add(mapOf(
                                    "userId" to it.id, "title" to title, "body" to body, "read" to false, "from" to "admin",
                                    "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                                    "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
                            }
                            c.toast("اتبعت"); title = ""; body = ""
                        }
                    }
                }
                5 -> item { AddProduct(auth, db) }
                6 -> items(requests, key = { it.id }) { r -> Request(r, auth, db) }
                7 -> item { SouqCategories(auth, db) }
                14 -> item { AdminRestaurants(auth, db) }
                8 -> item { ManagerDiscounts(products) }
                9 -> item { ManagerAds(auth, db) }
                11 -> item {
                    ManagerJoin(data["staff"].orEmpty()) { s, st -> s.reference.update("status", st).addOnFailureListener(::fail) }
                    CreateCourier()
                    CourierTable(data["couriers"].orEmpty(), orders, ::fail)
                }
                13 -> item {
                    val sold = mutableMapOf<String, Int>()
                    orders.filter { it.text("status") !in listOf("cancelled", "returned") }.forEach { o ->
                        (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                            val name = it["name"].toString()
                            sold[name] = (sold[name] ?: 0) + (it["qty"]?.toString()?.toIntOrNull() ?: 1)
                        }
                    }
                    Text("الأكثر مبيعًا")
                    sold.entries.sortedByDescending { it.value }.take(10).forEach { Text("${it.key} × ${it.value}") }
                }
            }
            item { OutlinedButton({ auth.signOut(); ok = false }, Modifier.fillMaxWidth()) { Text("خروج المدير") } }
        }
    }
}

fun upload(bytes: ByteArray, type: String, token: String): String {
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
            Text("🆕 $kind", color = Color(0xFFD32F2F), style = MaterialTheme.typography.titleMedium)
            Text(r.text("productName"), style = MaterialTheme.typography.titleLarge)
            val preview = remember(r.id) { d["imageData"]?.toString().orEmpty().takeIf { it.isNotEmpty() }
                ?.let { android.util.Base64.decode(it.substringAfter(","), android.util.Base64.DEFAULT) } }
            if (preview != null) coil.compose.AsyncImage(preview, null, Modifier.fillMaxWidth().height(150.dp))
            Text("التاجر: ${r.text("merchantName")}")
            if (type == "add") Text("السعر: ${d["price"]} | الكمية: ${d["stock"]}")
            if (type == "discount") Text("الخصم: ${d["discountValue"]}%")
            Row {
                Button({ approve() }, Modifier.weight(1f).padding(4.dp), enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))) { Text("✔ موافقة") }
                Button({ commit(false, "") }, Modifier.weight(1f).padding(4.dp), enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))) { Text("✖ رفض") }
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
        list.sortedBy { it.num("order") }.forEach { d ->
          key(d.id) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    if (d.text("image").isNotEmpty()) coil.compose.AsyncImage(d.text("image"), null, Modifier.fillMaxWidth().height(100.dp))
                    Toggle(d, d.text("name")) { c.toast("تعذر الحفظ: ${it.message}") }
                    TextButton({ target = d; pickOld.launch("image/*") }, enabled = !busy) { Text("📷 تغيير الصورة") }
                    var rename by remember(d.id) { mutableStateOf(d.text("name")) }
                    Field(rename, "اسم القسم") { rename = it }
                    Row {
                        TextButton({ if (rename.isNotBlank()) d.reference.update("name", rename.trim()).addOnSuccessListener { c.toast("اتغير الاسم") } }) { Text("حفظ الاسم") }
                        TextButton({ d.reference.update("image", "") }) { Text("إزالة الصورة") }
                    }
                    val ordered = list.sortedBy { it.num("order") }
                    fun move(step: Int) {
                        val from = ordered.indexOfFirst { it.id == d.id }
                        val to = from + step
                        if (from < 0 || to !in ordered.indices) return
                        val next = ordered.toMutableList().also { it.add(to, it.removeAt(from)) }
                        val batch = db.batch()
                        next.forEachIndexed { i, x -> batch.update(x.reference, "order", i) }
                        batch.commit().addOnFailureListener { c.toast("تعذر الترتيب") }
                    }
                    Row { TextButton({ move(-1) }) { Text("⬆️ لفوق") }; TextButton({ move(1) }) { Text("⬇️ لتحت") } }
                    ConfirmButton("🗑️ حذف القسم", "تحذف قسم ${d.text("name")}؟ منتجاته هتفضل موجودة من غير قسم.") {
                        d.reference.delete().addOnFailureListener { c.toast("تعذر الحذف: ${it.message}") }
                    }
                }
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
                        save(when (target) {
                            "logo" -> mapOf("logo" to url)
                            "food" -> mapOf("texts" to mapOf("foodImage" to url))
                            else -> mapOf("slides" to Config.slides + url)
                        })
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
        Big("🍽️ تغيير صورة المأكولات") { target = "food"; pick.launch("image/*") }
        DesignMenus(::save)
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
