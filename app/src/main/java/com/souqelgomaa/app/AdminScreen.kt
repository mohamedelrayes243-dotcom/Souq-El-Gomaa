@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.foundation.clickable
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
// دخول واحد: المدير بيستخدم نفس حساب التطبيق
fun staffApp(): FirebaseApp = FirebaseApp.getInstance()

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
                            Text("🕒 ${orderDate(o)}")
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
    LaunchedEffect(orders.size) { if (orders.isNotEmpty()) savePopular(orders) }
    val customers = data["customers"].orEmpty()
    val requests = data["requests"].orEmpty().filter { it.text("status") == "pending" }
    var picked by remember { mutableStateOf(setOf<String>()) }
    val bulkScope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    fun notice(to: String, t: String, b: String) {
        if (to.isNotEmpty()) db.collection("notifications").add(mapOf("userId" to to, "title" to t, "body" to b,
            "read" to false, "from" to "admin", "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
    }
    var q by remember(tab) { mutableStateOf("") }
    var report by remember(tab) { mutableStateOf<String?>(null) }
    // القديم: اللي خلص أو اتنقل بإيد المدير. المسح إخفاء بس والأوردر بيفضل في الحسابات
    fun cleared(o: DocumentSnapshot) = o.getBoolean("cleared") == true
    fun finished(o: DocumentSnapshot) = o.text("status") in listOf("delivered", "cancelled", "failed", "returned")
    fun old(o: DocumentSnapshot) = o.getBoolean("archived") == true || finished(o)
    fun flag(list: List<DocumentSnapshot>, field: String, value: Boolean) {
        list.chunked(400).forEach { part ->
            val batch = db.batch()
            part.forEach { batch.update(it.reference, field, value) }
            batch.commit().addOnFailureListener(::fail)
        }
    }
    fun found(o: DocumentSnapshot) = matches(q, o.text("code"), o.text("name"), o.text("phone"), o.text("city"), o.text("address"))
    Column(Modifier.fillMaxSize()) {
        var menu by remember { mutableStateOf(true) }
        val support = liveDocs("badgeSupport") { db.collection("support_chats").whereGreaterThan("unreadSupport", 0) }
        fun pending(n: String) = data[n].orEmpty().count { it.text("status") == "pending" }
        fun fromStore(kind: String) = requests.count { r -> data["staff"].orEmpty().any { it.id == r.text("merchantId") && it.text("business") == kind } }
        val badges = mapOf(1 to pending("orders"), 6 to requests.size, 11 to pending("couriers"), 16 to pending("staff"),
            18 to support.size, 14 to fromStore("restaurant"), 20 to fromStore("market"))
        val tabs = listOf("الرئيسية", "الطلبات", "المنتجات", "العملاء", "الإشعارات", "إضافة منتج", "طلبات التجار",
                "الأقسام", "الخصومات", "الإعلانات", "التصميم", "🛵 المناديب", "الشات", "الأكثر مبيعًا", "المطاعم", "💰 كشف الحسابات", "🏪 التجار", "🗄️ الأوردرات القديمة", "🎧 خدمة العملاء", "⭐ التقييمات", "🛒 السوبر ماركت", "🎯 بنر العروض", "➕ إنشاء حسابات العاملين", "🗺️ تعديل المناطق", "🎟️ الكوبونات", "🎯 بنرات العروض", "🏷️ وصل حديثاً والأكثر مبيعاً", "🔥 صفحة عروض الجمعة")
        TextButton({ menu = !menu }) { Text((if (menu) "▲ " else "▼ ") + "أقسام لوحة التحكم — ${tabs.getOrElse(tab) { "" }}") }
        if (menu) Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
            listOf("👷 حسابات العاملين" to listOf(22), "🏪 المتاجر والتجار" to listOf(16, 14, 20, 6),
                "📦 المنتجات" to listOf(2, 5, 7, 8), "🛒 الطلبات والتوصيل" to listOf(1, 17, 11, 23),
                "💰 التقارير والفلوس" to listOf(0, 15, 13, 24), "🎯 العروض والعلامات" to listOf(25, 26, 27), "👥 العملاء والتواصل" to listOf(3, 4, 12, 18, 19),
                "🎨 شكل التطبيق" to listOf(21, 10, 9)).forEach { (group, ids) ->
            Text(group, Modifier.padding(top = 8.dp, bottom = 2.dp), fontSize = 16.sp, color = Green)
            ids.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { i ->
                    val t = tabs.getOrElse(i) { "" }
                        Card(Modifier.weight(1f).padding(vertical = 3.dp).clickable { tab = i; menu = false },
                            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor =
                                if (tab == i) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                            val n = badges[i] ?: 0
                            Text(if (n > 0) "$t 🔴 $n" else t, Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp), fontSize = 12.sp, maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            }
        }
        Text(listOf("ملخص المتجر", "متابعة الطلبات وحالتها", "تعديل ومسح المنتجات", "بيانات العملاء", "إرسال إشعارات", "إضافة منتج جديد",
            "الموافقة على طلبات التجار", "أقسام المنتجات", "خصومات المنتجات", "الإعلانات", "تعديل شكل وكلام وصور التطبيق", "المناديب",
            "محادثات العملاء", "المنتجات الأكثر مبيعاً", "المطاعم ومنتجاتها", "الحسابات", "التجار", "الطلبات القديمة", "الرد على العملاء",
            "تقييمات العملاء", "السوبر ماركت ومنتجاته", "صور البنر الرئيسي ومدتها وكل صورة بتفتح إيه", "إنشاء وإيقاف ومسح حسابات التاجر والمندوب وخدمة العملاء والمطعم والسوبر ماركت", "إضافة ومسح مناطق التوصيل", "أكواد الخصم ومدتها", "١٠ صفحات عروض", "علامات المنتجات", "منتجات وأسعار عروض الجمعة").getOrElse(tab) { "" }, Modifier.padding(horizontal = 12.dp), fontSize = 12.sp)
        // اسم متجر كل تاجر بيتكتب على منتجاته عشان يظهر للعميل
        LaunchedEffect(data["staff"], products) {
            val names = data["staff"].orEmpty().associate { it.id to it.text("storeName").ifEmpty { it.text("name") } }
            val old = products.filter { val n = names[it.text("merchantId")].orEmpty(); n.isNotEmpty() && it.text("merchantName") != n }
            if (old.isNotEmpty()) {
                val batch = db.batch()
                old.take(400).forEach { batch.update(it.reference, "merchantName", names.getValue(it.text("merchantId"))) }
                batch.commit()
            }
        }
        StockSync(db, data["orders"].orEmpty())
        LaunchedEffect(tab) { adminQ = ""; q = "" }
        val rest = liveDocs("adminRest") { db.collection("restaurants") }
        val names = when (tab) {
            2, 8 -> products.map { it.text("name") }
            16 -> data["staff"].orEmpty().map { it.text("storeName").ifEmpty { it.text("name") } }
            11 -> data["couriers"].orEmpty().map { it.text("name") }
            7 -> Store.categories.map { it.name }
            14 -> rest.map { it.text("name") }
            9 -> liveDocs("adminAds") { db.collection("ads") }.map { it.text("title") }
            6 -> requests.map { it.text("merchantName") }
            else -> null
        }
        if (tab in listOf(1, 3, 17)) SouqSearch(q, "ابحث هنا") { q = it }
        else if (names != null && report == null) AdminSearch(names) { q = it }
        if (tab == 10) Box(Modifier.weight(1f)) { SouqDesign(auth, db) }
        else if (tab == 12) Box(Modifier.weight(1f)) { ManagerChats(db) }
        else if (tab == 18) Box(Modifier.weight(1f)) { SupportAdmin() }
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
                17 -> {
                    val past = orders.filter { !cleared(it) && old(it) }
                    val removed = orders.filter { cleared(it) }
                    item {
                        Text("المسح بيخفي الأوردر من القوائم بس، والحسابات مش بتتأثر", fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            ConfirmButton("✅ مسح المسلّمة", "تمسح الأوردرات اللي اتسلمت من القائمة؟") {
                                flag(past.filter { it.text("status") == "delivered" }, "cleared", true) }
                            ConfirmButton("🗄️ مسح القديمة", "تمسح كل الأوردرات القديمة من القائمة؟") { flag(past, "cleared", true) }
                            ConfirmButton("🗑️ مسح الكل", "تمسح كل الأوردرات حتى اللي لسه شغالة من قوائمك؟") {
                                flag(orders.filter { !cleared(it) }, "cleared", true) }
                        }
                        if (removed.isNotEmpty()) TextButton({ flag(removed, "cleared", false) }) { Text("↩️ استرجاع الممسوح (${removed.size})") }
                        if (past.isEmpty()) Text("مفيش أوردرات قديمة")
                    }
                    items(past.filter { found(it) }, key = { "old" + it.id }) { o ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${o.text("code")} — ${o.text("total")} ج.م — ${ar(o.text("status"))}")
                                Text("🕒 ${orderDate(o)}")
                                Text("${o.text("name")} | ${o.text("phone")}")
                                Text("${o.text("city")} - ${o.text("address")}")
                                if (o.text("status") == "delivered") ConfirmButton("↩️ تسجيل مرتجع", "تسجل الأوردر ${o.text("code")} مرتجع؟ هيتخصم من المبيعات.") {
                                    o.reference.update("status", "returned").addOnFailureListener(::fail)
                                }
                                if (!finished(o)) TextButton({ o.reference.update("archived", false).addOnFailureListener(::fail) }) {
                                    Text("رجوع للطلبات الحالية")
                                }
                                TextButton({ o.reference.update("cleared", true).addOnFailureListener(::fail) }) { Text("مسح من القائمة") }
                            }
                        }
                    }
                }
                1 -> {
                  item {
                    Big("📤 مشاركة الطلبات الحالية PDF") {
                        val list = orders.filter { !cleared(it) && !old(it) && found(it) }
                        sharePdf(c, "الطلبات الحالية", listOf("عدد الطلبات: ${list.size}"), listOf(PdfSection("الطلبات",
                            listOf("الأوردر", "التاريخ", "العميل", "العنوان", "الإجمالي", "الحالة"),
                            list.map { listOf(it.text("code"), orderDate(it), "${it.text("name")}\n${it.text("phone")}",
                                "${it.text("city")} - ${it.text("address")}", it.text("total"), ar(it.text("status"))) })))
                    }
                  }
                  items(orders.filter { !cleared(it) && !old(it) && found(it) }, key = { it.id }) { o ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${o.text("code")} — ${o.text("total")} ج.م")
                            Text("🕒 ${orderDate(o)}")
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
                            ConfirmButton("📥 نقل للأوردرات القديمة", "تنقل الطلب ${o.text("code")} للقديمة؟") {
                                o.reference.update("archived", true).addOnFailureListener(::fail)
                            }
                        }
                    }
                }
                }
                2 -> items(products.filter { matches(q, it.text("name"), it.text("categoryName")) }.sortedBy { it.text("name") }, key = { it.id }) { p ->
                    var open by remember { mutableStateOf(false) }
                    var confirm by remember { mutableStateOf(false) }
                    val keys = listOf("name" to "الاسم", "price" to "السعر", "stock" to "الكمية المتوفرة",
                        "description" to "الوصف", "specs" to "المواصفات (كل ميزة في سطر)")
                    var edit by remember(open) { mutableStateOf(keys.map { p.text(it.first) }) }
                    var unit by remember(open) { mutableStateOf(p.text("unit").ifEmpty { "قطعة" }) }
                    var sizes by remember(open) { mutableStateOf(readSizes(p.get("sizes")).map { amount(it.first) to amount(it.second) }) }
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
                                UnitFields(unit, { unit = it }, sizes) { sizes = it }
                                Big("حفظ التعديلات") {
                                    val price = edit[1].toDoubleOrNull()
                                    val stock = edit[2].toIntOrNull()
                                    if (edit[0].isBlank() || price == null || stock == null) c.toast("راجع الاسم والسعر والكمية")
                                    else p.reference.update(mapOf("name" to edit[0].trim(), "price" to price, "stock" to stock,
                                        "description" to edit[3], "specs" to edit[4], "unit" to unit, "sizes" to sizesData(sizes)))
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
                3 -> item { ManagerCustomers(customers, data["staff"].orEmpty(), data["couriers"].orEmpty(), orders, q) }
                4 -> item {
                    var message by remember { mutableStateOf(false) }
                    var one by remember { mutableStateOf("") }
                    var audience by remember { mutableStateOf(0) }
                    val labels = listOf("العملاء", "التجار", "المناديب", "الجميع")
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        labels.forEachIndexed { n, label ->
                            FilterChip(audience == n, { audience = n; one = "" }, { Text(label) }, Modifier.padding(3.dp))
                        }
                    }
                    if (audience == 0) Row(Modifier.horizontalScroll(rememberScrollState())) {
                        FilterChip(one.isEmpty(), { one = "" }, { Text("👥 كل العملاء") }, Modifier.padding(3.dp))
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
                    Big(if (one.isEmpty()) "إرسال إلى ${labels[audience]}" else "إرسال للعميل المختار") {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            val clients = customers.map { it.id }.filter { one.isEmpty() || it == one }
                            val merchants = data["staff"].orEmpty().filter { it.text("role") == "merchant" }.map { it.id }
                            val couriers = data["couriers"].orEmpty().map { it.id }
                            val ids = when (audience) {
                                0 -> clients; 1 -> merchants; 2 -> couriers
                                else -> clients + merchants + couriers
                            }.distinct()
                            ids.forEach {
                                db.collection(if (message) "messages" else "notifications").add(mapOf(
                                    "userId" to it, "title" to title, "body" to body, "read" to false, "from" to "admin",
                                    "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                                    "createdAt" to FieldValue.serverTimestamp())).addOnFailureListener(::fail)
                            }
                            if (ids.isEmpty()) c.toast("مفيش مستلمين")
                            else { c.toast("اتبعت لـ ${ids.size}"); title = ""; body = "" }
                        }
                    }
                }
                5 -> item { AddProduct(auth, db) }
                6 -> {
                    val shownRequests = requests.filter { matches(adminQ, it.text("merchantName")) }
                    // العروض الخاصة محتاجة مبلغ وعمولة لكل طلب، فمش داخلة في الموافقة الجماعية
                    val bulk = shownRequests.filter { it.text("type") != "homeoffer" }
                    val chosen = bulk.filter { it.id in picked }
                    if (bulk.isNotEmpty()) item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(chosen.size == bulk.size, { on -> picked = if (on) bulk.map { it.id }.toSet() else emptySet() })
                            Text("تحديد الكل", Modifier.weight(1f))
                            TextButton(enabled = chosen.isNotEmpty(), onClick = {
                                chosen.forEach { r -> approveRequest(r, auth, db, bulkScope) { e -> if (e != null) fail(e) } }
                                picked = emptySet()
                            }) { Text("✔ موافقة على المحدد (${chosen.size})") }
                        }
                        Big("✔ الموافقة على الكل (${bulk.size})") {
                            bulk.forEach { r -> approveRequest(r, auth, db, bulkScope) { e -> if (e != null) fail(e) } }
                            picked = emptySet()
                        }
                    }
                    items(shownRequests, key = { it.id }) { r ->
                        if (r.text("type") == "homeoffer") HomeOfferRequest(r, auth, db) else Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(r.id in picked, { on -> picked = if (on) picked + r.id else picked - r.id })
                                Text("تحديد")
                            }
                            Request(r, auth, db)
                        }
                    }
                }
                15 -> item { AccountingAdmin(db) }
                7 -> item { SouqCategories(auth, db) }
                14 -> item { Column { AdminRestaurants(auth, db) } }
                20 -> item { AdminRestaurants(auth, db, true) }
                21 -> item { BannerAdmin(auth, db) }
                22 -> item { AccountsAdmin(db) }
                25 -> item { BannersAdmin(auth, db, products) }
                26 -> item { TagsAdmin(products) }
                27 -> item { FridayAdmin(products) }
                24 -> item { CouponsAdmin(db) }
                23 -> item { AreasAdmin(db, data["couriers"].orEmpty()) }
                8 -> item { ManagerDiscounts(products.filter { matches(adminQ, it.text("name")) }.sortedBy { it.text("name") }) }
                9 -> item { ManagerAds(auth, db) }
                11 -> item {
                    val closed = orders.filter { finished(it) && (it.text("deliveryId").isNotEmpty() || it.text("courierId").isNotEmpty()) }
                    val waiting = closed.filter { it.getBoolean("courierArchived") != true }
                    Text("🗄️ طلبات المناديب المؤرشفة: ${closed.size - waiting.size}")
                    if (waiting.isNotEmpty()) Big("🗄️ أرشفة كل الطلبات القديمة (${waiting.size})") { flag(waiting, "courierArchived", true) }
                    CourierTable(data["couriers"].orEmpty().filter { matches(adminQ, it.text("name")) }.sortedBy { it.text("name") }, orders, ::fail)
                    CourierAreas(data["couriers"].orEmpty())
                }
                16 -> item {
                    val shop = data["staff"].orEmpty().find { it.id == report }
                    var accounts by remember(report) { mutableStateOf(false) }
                    if (shop != null && accounts) StoreReport(shop, db) { accounts = false }
                    else if (shop != null) StoreControl(shop, products.filter { it.text("merchantId") == shop.id }, orders,
                        { accounts = true }, { report = null })
                    else Column {
                        MerchantTable(data["staff"].orEmpty().sortedBy { it.text("storeName").ifEmpty { it.text("name") } }, products, orders, q, ::fail) { report = it }
                    }
                }
                13 -> item { BestSellers(orders, data["staff"].orEmpty(), products) }
                19 -> item { AdminRatings(orders) }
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
    var unit by remember { mutableStateOf("قطعة") }
    var sizes by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("اسم المنتج", "السعر", "الكمية", "الوصف", "المواصفات (كل ميزة في سطر)").forEachIndexed { i, l ->
            Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
        }
        UnitFields(unit, { unit = it }, sizes) { sizes = it }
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
                                "unit" to unit, "sizes" to sizesData(sizes),
                                "image" to url, "imageUrl" to url, "active" to true, "showOnHome" to true,
                                "discountActive" to false, "createdAt" to FieldValue.serverTimestamp())).addOnSuccessListener {
                                c.toast("اتضاف المنتج"); f = List(5) { "" }; sizes = emptyList(); image = null; busy = false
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

private fun decideRequest(r: DocumentSnapshot, ok: Boolean, url: String, db: FirebaseFirestore, done: (Exception?) -> Unit) {
    val d = r.get("data") as? Map<*, *> ?: emptyMap<Any, Any>()
    val type = r.text("type")
        db.runTransaction { tx ->
            val pending = tx.get(r.reference).getString("status") == "pending"
            if (pending) {
                val products = db.collection("products")
                if (ok && type == "add") tx.set(products.document(), mapOf("name" to d["name"], "price" to d["price"],
                    "stock" to d["stock"], "categoryId" to d["categoryId"], "categoryName" to d["categoryName"],
                    "description" to d["description"], "specs" to (d["specs"] ?: ""), "unit" to (d["unit"] ?: ""), "sizes" to (d["sizes"] ?: emptyList<Any>()), "merchantId" to r.text("merchantId"), "restaurantId" to (d["restaurantId"] ?: ""), "section" to (d["section"] ?: ""), "recipe" to (d["recipe"] ?: ""), "colors" to (d["colors"] ?: ""), "variantStock" to (d["variantStock"] ?: ""), "clothSizes" to (d["clothSizes"] ?: ""), "calories" to (d["calories"] ?: ""),
                    "protein" to (d["protein"] ?: ""), "fat" to (d["fat"] ?: ""), "image" to url, "imageUrl" to url, "active" to true,
                    "discountActive" to false, "createdAt" to FieldValue.serverTimestamp()))
                if (ok && type == "friday") tx.update(products.document(r.text("productId")), "fridayPrice", d["price"])
            if (ok && type == "stock") tx.update(products.document(r.text("productId")),
                d.entries.filter { it.key == "stock" || it.key == "variantStock" }.associate { "${it.key}" to (it.value as Any) })
            if (ok && type == "delete") tx.delete(products.document(r.text("productId")))
                if (ok && type == "discount") tx.update(products.document(r.text("productId")), mapOf("discountActive" to true,
                    "discountType" to "percentage", "discountValue" to d["discountValue"], "discountStartAt" to null, "discountEndAt" to null))
                tx.update(r.reference, mapOf("status" to if (ok) "approved" else "rejected",
                    "decidedAt" to FieldValue.serverTimestamp(), "data.imageData" to ""))
            }
            pending
        }.addOnSuccessListener { changed ->
            if (changed && r.text("merchantId").isNotEmpty()) db.collection("notifications").add(mapOf(
                "userId" to r.text("merchantId"), "title" to if (ok) "تمت الموافقة" else "تم الرفض",
                "body" to r.text("productName"), "read" to false, "from" to "admin",
                "date" to java.text.DateFormat.getDateTimeInstance().format(Date()),
                "createdAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener { done(null) }.addOnFailureListener { done(it) }
}

private fun approveRequest(r: DocumentSnapshot, auth: FirebaseAuth, db: FirebaseFirestore,
                           scope: kotlinx.coroutines.CoroutineScope, done: (Exception?) -> Unit) {
    val d = r.get("data") as? Map<*, *> ?: emptyMap<Any, Any>()
    val img = d["imageData"]?.toString().orEmpty()
    if (r.text("type") != "add" || img.isEmpty()) return decideRequest(r, true, d["image"]?.toString().orEmpty(), db, done)
    auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
        scope.launch {
            try {
                val url = withContext(Dispatchers.IO) {
                    upload(android.util.Base64.decode(img.substringAfter(","), android.util.Base64.DEFAULT), "image/jpeg", t.token!!)
                }
                decideRequest(r, true, url, db, done)
            } catch (e: Exception) { done(e) }
        }
    }.addOnFailureListener { done(it) }
}

@Composable
private fun Request(r: DocumentSnapshot, auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val d = r.get("data") as? Map<*, *> ?: emptyMap<Any, Any>()
    val type = r.text("type")
    fun failed(e: Exception) { busy = false; c.toast("تعذر التنفيذ: ${e.message}") }
    fun reject() {
        busy = true
        decideRequest(r, false, "", db) { e -> if (e != null) failed(e) }
    }
    fun approve() {
        busy = true
        approveRequest(r, auth, db, scope) { e -> if (e != null) failed(e) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            val kind = mapOf("add" to "إضافة منتج", "delete" to "إلغاء منتج", "discount" to "خصم", "friday" to "عرض الجمعة: ${d["price"]} ج.م",
        "stock" to "تعديل مخزون: ${d["stock"] ?: d["variantStock"]}")[type]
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
                Button({ reject() }, Modifier.weight(1f).padding(4.dp), enabled = !busy,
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
        list.filter { matches(adminQ, it.getString("name").orEmpty()) }.sortedBy { it.num("order") }.forEach { d ->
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
    var slideHours by remember { mutableStateOf("") }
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
                            "slides" -> mapOf("slides" to Config.slides + url, "texts" to mapOf("end|$url" to
                                (slideHours.toDoubleOrNull()?.let { (System.currentTimeMillis() + it * 3600000).toLong().toString() } ?: "")))
                            "slides2" -> mapOf("slides2" to Config.slides2 + url)
                            else -> mapOf("texts" to mapOf(target to url))
                        })
                    } catch (e: Exception) { c.toast(e.message ?: "تعذر رفع الصورة") }
                    busy = false
                }
            }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
        }
    }
    fun image(to: String) { target = to; pick.launch("image/*") }
    fun show(key: String, on: Boolean) = save(mapOf("hidden" to if (on) Config.hidden - key else Config.hidden + key))

    var page by remember { mutableStateOf("الرئيسية") }
    @Composable
    fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
        var open by remember { mutableStateOf(false) }
        val of = when {
            "المأكولات" in title || "البنر الرئيسي" in title || listOf("البنر السفلي", "الشحن", "الإعلانات", "مربعات", "الطولية", "كروت", "أقسام الرئيسية").any { it in title } -> "الرئيسية"
            "صفحة المطاعم" in title -> "المطاعم"
            "السوبر ماركت" in title -> "السوبر ماركت"
            "ترتيب الأقسام" in title -> "الأقسام"
            "السلة" in title -> "السلة"
            "الدخول" in title -> "التسجيل"
            else -> "المتجر كله"
        }
        if (of == page) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text((if (open) "▼ " else "◀ ") + title, Modifier.fillMaxWidth().clickable { open = !open }.padding(4.dp), fontSize = 18.sp)
                Text(listOf("بيانات" to "اسم المتجر وأرقامه ونبذة عنه", "اللون" to "لون التطبيق والشعار",
                    "البنر العلوي" to "صور أول الشاشة، ومدتها، وكل صورة بتودي فين، وزرارها", "البنر السفلي" to "صور بتتقلب في أسفل الرئيسية",
                    "الإعلانات" to "سعر ساعة إعلان التاجر وإظهار المربعات", "ترتيب الأقسام" to "ترتيب أقسام المنتجات: بإيدك أو بالأكثر طلباً",
                    "صفحة السوبر" to "جملة العرض في صفحة السوبر ماركت", "مربعات" to "صور وكلام وإخفاء المربعات",
                    "الطولية" to "صور طولية جنب بعض وكل واحدة بتودي فين", "حجم" to "تكبير أو تصغير كل حاجة",
                    "كروت" to "كارت الخصم وكارت الشحن", "العناوين" to "تغيير الكتابة في التطبيق", "القائمة" to "أسماء وأيقونات القائمة اللي تحت",
                    "إخفاء" to "البحث والمساعد والمحادثة", "أقسام الرئيسية" to "إظهار وإخفاء وترتيب كل أجزاء الرئيسية")
                    .firstOrNull { it.first in title }?.second.orEmpty(), fontSize = 12.sp)
                if (open) content()
            }
        }
    }
    @Composable
    fun Edit(label: String, value: String, store: (String) -> Unit) {
        var v by remember(value) { mutableStateOf(value) }
        Field(v, label) { v = it }
        if (v != value) TextButton({ store(v.trim()) }) { Text("💾 حفظ") }
    }
    @Composable
    fun Words(key: String, label: String) = Edit("$label (فاضي = الأصلي)", Config.texts[key].orEmpty()) { save(mapOf("texts" to mapOf(key to it))) }
    @Composable
    fun Toggle2(key: String, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(Config.shows(key), { show(key, it) })
    }
    @Composable
    fun Pictures(field: String, list: List<String>) {
        Big("➕ إضافة صورة (${list.size})") { image(field) }
        list.forEach { url ->
            coil.compose.AsyncImage(url, null, Modifier.fillMaxWidth().height(110.dp))
            TextButton({ save(mapOf(field to list - url)) }) { Text("🗑️ حذف الصورة") }
        }
    }
    @Composable
    fun OnePicture(key: String, label: String) {
        Big("🖼️ $label") { image(key) }
        Config.texts[key]?.takeIf { it.isNotBlank() }?.let { coil.compose.AsyncImage(it, label, Modifier.fillMaxWidth().height(100.dp)) }
        if (!Config.texts[key].isNullOrBlank()) TextButton({ save(mapOf("texts" to mapOf(key to ""))) }) { Text("🗑️ حذف $label") }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (busy) Text("جاري رفع الصورة...")
        Text("اختار الصفحة اللي عايز تعدلها")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf("الرئيسية", "المطاعم", "السوبر ماركت", "الأقسام", "السلة", "التسجيل", "المتجر كله").forEach { p ->
                FilterChip(page == p, { page = p }, { Text(p) }, Modifier.padding(3.dp))
            }
        }
        Group("🖼️ البنر الرئيسي (الصور ومدتها)") { BannerAdmin(auth, db) }
        Group("🍔 بنر المأكولات في الرئيسية") { OnePicture("foodImage", "صورة بنر المأكولات"); Words("foodButton", "كلام الزرار") }
        Group("🏷️ شارات المنتج (أقسام الرئيسية)") {
            listOf("best" to "الأكثر مبيعاً", "new" to "وصل حديثاً", "today" to "عرض اليوم", "sale" to "نسبة الخصم").forEach { (k, l) -> Toggle2("badge:$k", "إظهار $l") }
            Words("badgeBest", "كلمة الأكثر مبيعاً"); Words("badgeNew", "كلمة وصل حديثاً"); Words("badgeToday", "كلمة عرض اليوم")
            Words("badgeDays", "المنتج يفضل «وصل حديثاً» كام يوم (14)")
        }
        Group("🔥 صورة عروض اليوم (أقسام الرئيسية)") { OnePicture("offersImage", "صورة عروض اليوم"); Words("conditionText", "كلام حالة المنتج") }
        Group("📢 شريط الإعلانات (أقسام الرئيسية)") {
            Toggle2("ticker", "إظهار الشريط"); Words("tickerText", "كلام الإعلان اللي بيتحرك")
        }
        Group("🔥 صفحة عروض الجمعة (أقسام الرئيسية)") {
            Words("fridayTitle", "عنوان البنر"); Words("fridayText", "الكلام اللي تحته"); Words("fridayButton", "كلام الزرار")
            OnePicture("fridayImage", "صورة بنر الجمعة")
        }
        Group("🛒 كلام السلة") { Words("cartEmpty", "السلة الفاضية: العنوان") }
        Group("🔑 شاشة الدخول") { Words("loginSub", "الجملة تحت اللوجو") }
        Group("🏪 بيانات المتجر") {
            Edit("اسم المتجر", Config.name) { save(mapOf("name" to it)) }
            Edit("رقم خدمة العملاء", Config.phone) { save(mapOf("phone" to it)) }
            Edit("رقم الواتساب", Config.whatsapp) { save(mapOf("whatsapp" to it)) }
            Edit("التليفون الأرضي", Config.landline) { save(mapOf("landline" to it)) }
            Edit("عن المتجر", Config.about) { save(mapOf("about" to it)) }
        }
        Group("🎨 اللون والشعار") {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("لون المتجر" to "0F4D36", "أسود" to "111111", "أزرق" to "0D47A1", "أحمر" to "B71C1C", "بنفسجي" to "4A148C")
                    .forEach { (label, hex) -> FilterChip(false, { save(mapOf("color" to hex)) }, { Text(label) }, Modifier.padding(3.dp)) }
            }
            Big("🖼️ تغيير الشعار") { image("logo") }
        }
        Group("🖼️ البنر السفلي") { Pictures("slides2", Config.slides2) }
        listOf(Triple("food", "المطاعم", "🍽️ بنر صفحة المطاعم"), Triple("market", "السوبر ماركت", "🧺 بنر السوبر ماركت")).forEach { (k, l, title) ->
            Group(title) {
                Words("${k}Title", "اسم الصفحة"); Words("${k}BannerTitle", "عنوان البنر")
                Words("${k}BannerText", "الكلام اللي تحته"); Words("${k}BannerButton", "كلام الزرار")
                OnePicture("${k}BannerImage", "صورة بنر $l")
            }
        }
        Group("🚚 الشحن المجاني") { Words("freeShipOver", "الشحن مجاني للطلبات من (بالجنيه) — فاضي = مقفول") }
        Group("📢 الإعلانات المدفوعة") { Words("hourPrice", "سعر ساعة الإعلان بالجنيه"); Words("dayPrice", "سعر يوم الإعلان بالجنيه"); Toggle2("tiles", "مربعين الإعلانات") }
        Group("🗂️ ترتيب الأقسام") {
            Row { listOf("يدوي" to "manual", "الأكثر طلباً" to "popular").forEach { (label, v) ->
                FilterChip((Config.texts["catSort"] ?: "manual") == v, { save(mapOf("texts" to mapOf("catSort" to v))) }, { Text(label) }, Modifier.padding(3.dp)) } }
            val main = Store.categories.filter { it.parent.isEmpty() }
            if (Config.texts["catSort"] != "popular") main.forEachIndexed { i, k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k.name, Modifier.weight(1f))
                    fun move(to: Int) {
                        val list = main.toMutableList()
                        java.util.Collections.swap(list, i, to)
                        val batch = db.batch()
                        list.forEachIndexed { n, x -> batch.update(db.collection("categories").document(x.id), "order", n) }
                        batch.commit().addOnFailureListener { c.toast("تعذر الترتيب") }
                    }
                    TextButton({ move(i - 1) }, enabled = i > 0) { Text("▲") }
                    TextButton({ move(i + 1) }, enabled = i < main.lastIndex) { Text("▼") }
                }
            }
        }
        Group("🛒 صفحة السوبر ماركت") { Words("marketBanner", "جملة العرض تحت المتاجر (مثلاً: توصيل مجاني على أول طلب)") }
        Group("🟦 مربعات المطاعم والأقسام") {
            Words("tileLabel:food", "كلمة مربع المطاعم"); Words("tileLabel:market", "كلمة مربع السوبر ماركت"); Words("tileLabel:cats", "كلمة مربع الأقسام")
            Text("لون خلفية الكلمة")
            Row { listOf("أصفر" to "", "أسود" to "111111", "أحمر" to "B71C1C", "أزرق" to "0D47A1").forEach { (l, v) ->
                FilterChip(Config.texts["tileColor"].orEmpty() == v, { save(mapOf("texts" to mapOf("tileColor" to v))) }, { Text(l) }, Modifier.padding(2.dp)) } }
            (listOf("ad_food" to "المربع الكبير: المطاعم", "ad_market" to "المربع الكبير: السوبر ماركت", "ad_cats" to "المربع الكبير: الأقسام", "all" to "كل الأقسام",
                "food" to "المطاعم") + Store.categories.filter { it.parent.isEmpty() }.map { it.id to it.name })
                .forEach { (key, label) -> Toggle2("tile:$key", label); OnePicture("tileImage:$key", "صورة $label") }
        }
        Group("📐 البنرات الطولية") {
            (1..6).forEach { n ->
                Toggle2("tall$n", "البنر الطولي $n"); OnePicture("tall${n}Image", "صورة البنر الطولي $n")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("all" to "المنتجات", "list/offers" to "العروض", "food" to "المطاعم", "market" to "السوبر ماركت", "cats" to "الأقسام").forEach { (v, l) ->
                        FilterChip((Config.texts["tall${n}Link"] ?: "all") == v, { save(mapOf("texts" to mapOf("tall${n}Link" to v))) }, { Text(l) }, Modifier.padding(2.dp))
                    }
                }
            }
        }
        Group("🔍 حجم العناصر") {
            Row { listOf("صغير" to "0.8", "متوسط" to "0.88", "كبير" to "1.0").forEach { (label, v) ->
                FilterChip((Config.texts["scale"] ?: "0.88") == v, { save(mapOf("texts" to mapOf("scale" to v))) }, { Text(label) }, Modifier.padding(3.dp)) } }
        }
        Group("🎁 كروت الخصم والشحن") {
            listOf("promo1" to "الكارت اليمين", "promo2" to "الكارت الشمال").forEach { (key, label) ->
                Toggle2("${key}card", label); Words(key, "كلام $label"); Words("${key}Button", "زرار $label")
                OnePicture("${key}Image", "صورة $label")
            }
        }
        Group("✏️ العناوين والنصوص") {
            Words("marketTitle", "عنوان صفحة السوبر ماركت"); Words("cartEmpty", "السلة الفاضية: العنوان"); Words("cartEmptySub", "السلة الفاضية: السطر التاني")
            Words("loginSub", "الجملة في شاشة الدخول")
            Words("offers", "عروض اليوم"); Words("best", "الأكثر مبيعاً"); Words("new", "وصل حديثاً"); Words("products", "المنتجات")
            Words("footerTitle", "أسفل الصفحة"); Words("copyright", "سطر الحقوق"); Words("foodButton", "زر المأكولات")
            OnePicture("foodImage", "صورة المأكولات")
        }
        Group("📱 القائمة السفلية") {
            listOf("home" to "الرئيسية", "food" to "المطاعم", "all" to "المنتجات", "favs" to "المفضلة", "cart" to "السلة", "settings" to "حسابي").forEach { (r, t) ->
                Words("tab:$r", "اسم $t"); Words("icon:tab:$r", "أيقونة $t (إيموجي)")
                if (r != "settings") Toggle2("tab:$r", "إظهار $t")
            }
        }
        Group("👁️ إظهار وإخفاء") {
            listOf("hdr:logo" to "اللوجو", "search" to "البحث", "hdr:theme" to "زرار الوضع الليلي", "hdr:messages" to "أيقونة الرسائل",
                "hdr:notifications" to "أيقونة الإشعارات", "tab:friday" to "عروض الجمعة", "tab:favs" to "المفضلة", "tab:cart" to "السلة",
                "footer" to "آخر الصفحة (خدمة العملاء وعن المتجر)", "support" to "زرار خدمة العملاء العايم", "ai" to "المساعد الذكي",
                "chat" to "زر المحادثة", "sound" to "أصوات الأزرار").forEach { (k, l) -> Toggle2(k, l) }
        }
        Group("↕️ أقسام الرئيسية وترتيبها") {
            val labels = mapOf("ship" to "🚚 شريط الشحن المجاني", "tiles" to "🏬 المربعات التلاتة", "banner" to "🖼️ البنر الرئيسي",
                "cats" to "🗂️ صف الأقسام", "offerstrip" to "🎯 بنرات العروض الطولية", "products" to "📦 المنتجات", "offers" to "🔥 منتجات عروض اليوم",
                "promos" to "🏷️ كارت الخصم وكارت الشحن", "ads" to "📢 الإعلانات", "offersbanner" to "🔥 بنر عروض اليوم",
                "food" to "🍔 بنر المأكولات", "banner2" to "🖼️ البنر السفلي", "tall1" to "🖼️ الصور الطولية القديمة")
            Text("الترتيب من فوق لتحت زي ما العميل بيشوفه")
            Config.order.forEachIndexed { i, key ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(labels[key] ?: key)
                        val empty = key == "ship" && Config.texts["freeShipOver"].isNullOrBlank()
                        Text(if (!Config.shows(key)) "مخفي" else if (empty) "فاضي: اكتب حد الشحن المجاني" else "ظاهر", fontSize = 11.sp, color = Color.Gray)
                    }
                    fun move(to: Int) {
                        val list = Config.order.toMutableList()
                        java.util.Collections.swap(list, i, to)
                        save(mapOf("order3" to list))
                    }
                    TextButton({ move(i - 1) }, enabled = i > 0) { Text("▲") }
                    TextButton({ move(i + 1) }, enabled = i < Config.order.lastIndex) { Text("▼") }
                    Switch(Config.shows(key), { show(key, it) })
                }
            }
        }
    }
}