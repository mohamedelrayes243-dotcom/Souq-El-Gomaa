package com.souqelgomaa.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Red = Color(0xFFD32F2F)

@Composable
fun ConfirmButton(label: String, question: String, action: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text(question) },
        confirmButton = { TextButton({ ask = false; action() }) { Text("تأكيد", color = Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("رجوع") } })
    TextButton({ ask = true }) { Text(label, color = Red) }
}

// جدول بيتسحب يمين وشمال
@Composable
fun Table(head: List<Pair<String, Dp>>, rows: List<List<@Composable () -> Unit>>) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.background(Green)) {
            head.forEach { (t, w) -> Text(t, Modifier.width(w).padding(8.dp), color = Color.White) }
        }
        rows.forEachIndexed { i, row ->
            Row(Modifier.background(if (i % 2 == 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically) {
                row.forEachIndexed { j, cell -> Box(Modifier.width(head[j].second).padding(8.dp)) { cell() } }
            }
            HorizontalDivider()
        }
    }
    if (rows.isEmpty()) Text("مفيش بيانات لسه", Modifier.padding(16.dp))
}

private fun cell(text: String): @Composable () -> Unit = { Text(text, fontSize = 13.sp) }

@Composable
fun ManagerCustomers(customers: List<DocumentSnapshot>, staff: List<DocumentSnapshot>,
                     couriers: List<DocumentSnapshot>, orders: List<DocumentSnapshot>, q: String = "") {
    val ids = (customers + staff + couriers).map { it.id }.distinct().filter { id ->
        matches(q, (customers + staff + couriers).filter { it.id == id }
            .joinToString(" ") { "${it.text("name")} ${it.text("email")} ${it.text("phone")}" })
    }
    Table(listOf("الاسم" to 120.dp, "الإيميل" to 190.dp, "التليفون" to 120.dp, "النوع" to 80.dp), ids.map<String, List<@Composable () -> Unit>> { id ->
        val docs = listOfNotNull(customers.find { it.id == id }, staff.find { it.id == id }, couriers.find { it.id == id })
        fun first(key: String) = docs.map { it.text(key) }.firstOrNull { it.isNotBlank() }.orEmpty()
        val kind = when {
            id == ADMIN_ID -> "المدير"
            staff.any { it.id == id && it.text("role") == "merchant" && it.text("status") == "approved" } -> "تاجر"
            couriers.any { it.id == id && it.text("status") == "approved" } -> "مندوب"
            else -> "عميل"
        }
        val phone = first("phone").ifBlank { orders.firstOrNull { it.text("userId") == id }?.text("phone").orEmpty() }
        listOf(cell(first("name")), cell(first("email")), cell(phone), cell(kind))
    })
}

@Composable
fun MerchantTable(staff: List<DocumentSnapshot>, products: List<DocumentSnapshot>, orders: List<DocumentSnapshot>,
                  q: String, fail: (Exception) -> Unit, report: (String) -> Unit) {
    val c = LocalContext.current
    val rates = liveDocs("tableRates") { db.collection("merchants") }.associate { it.id to it.num("commission") }
    Text("🏪 التجار", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    val shops = staff.filter { it.text("role") == "merchant" &&
        matches(q, it.text("storeName"), it.text("name"), it.text("phone")) }.sortedBy { it.text("status") != "pending" }
    val rows = shops.map<DocumentSnapshot, List<@Composable () -> Unit>> { s ->
        val id = s.id
        // عدد القطع المباعة في الأوردرات اللي اتسلمت
        val sold = orders.filter { it.text("status") == "delivered" }.sumOf { o ->
            (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().filter { it["merchantId"] == id }
                .sumOf { it["qty"]?.toString()?.toDoubleOrNull() ?: 0.0 }
        }
        val state = mapOf("pending" to "⏳ مستني", "approved" to "✅ شغال", "rejected" to "⛔ موقوف")[s.text("status")].orEmpty()
        val open: @Composable () -> Unit = {
            TextButton({ report(id) }) { Text("📄 " + s.text("storeName").ifEmpty { s.text("name") }) }
        }
        val commission: @Composable () -> Unit = {
            val rate = rates[id] ?: 0.0
            var input by remember(id, rate) { mutableStateOf(amount(rate)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.width(80.dp), singleLine = true, suffix = { Text("%") })
                TextButton({
                    val v = input.toDoubleOrNull()
                    if (v == null || v < 0 || v > 100) c.toast("نسبة غير صحيحة")
                    else db.collection("merchants").document(id)
                        .set(mapOf("name" to s.text("name"), "commission" to v), com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener { c.toast("اتحفظت العمولة") }.addOnFailureListener(fail)
                }) { Text("💾") }
            }
        }
        val actions: @Composable () -> Unit = {
            Row {
                if (s.text("status") != "approved") TextButton({ s.reference.update("status", "approved").addOnFailureListener(fail) }) { Text("تفعيل") }
                if (s.text("status") != "rejected") TextButton({ s.reference.update("status", "rejected").addOnFailureListener(fail) }) { Text("إيقاف") }
                ConfirmButton("🗑️ مسح", "تمسح بيانات التاجر ${s.text("name")}؟") { s.reference.delete().addOnFailureListener(fail) }
            }
        }
        listOf(open, cell("${products.count { it.text("merchantId") == id }}"), cell(amount(sold)), commission,
            cell(s.text("name")), cell(s.text("phone")), cell(state), actions)
    }
    Table(listOf("المتجر" to 150.dp, "المنتجات" to 80.dp, "المبيعات" to 80.dp, "العمولة" to 160.dp,
        "التاجر" to 110.dp, "التليفون" to 120.dp, "الحالة" to 90.dp, "الإجراء" to 260.dp), rows)
}

@Composable
fun CourierTable(couriers: List<DocumentSnapshot>, orders: List<DocumentSnapshot>, fail: (Exception) -> Unit) {
    Text("🛵 المناديب", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    val rows = couriers.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L }.map { m ->
        val stars: @Composable () -> Unit = {
            Row {
                (1..5).forEach { s ->
                    Text(if (s <= m.num("rating")) "★" else "☆", Modifier.clickable {
                        m.reference.update("rating", s).addOnFailureListener(fail)
                    }.padding(2.dp), color = Gold, fontSize = 22.sp)
                }
            }
        }
        val actions: @Composable () -> Unit = {
            Row {
                if (m.text("status") != "approved") TextButton({ m.reference.update("status", "approved").addOnFailureListener(fail) }) { Text("قبول") }
                if (m.text("status") != "rejected") TextButton({ m.reference.update("status", "rejected").addOnFailureListener(fail) }) {
                    Text(if (m.text("status") == "approved") "إيقاف" else "رفض", color = Red)
                }
                ConfirmButton("🗑️ مسح", "تمسح بيانات المندوب ${m.text("name")}؟") { m.reference.delete().addOnFailureListener(fail) }
            }
        }
        listOf(cell(m.text("name")), cell(m.text("phone")), cell(m.text("address")),
            cell("${orders.count { it.text("courierId") == m.id }}"),
            cell("${orders.count { it.text("courierId") == m.id && it.text("status") == "delivered" }}"),
            cell("${orders.count { it.text("courierId") == m.id && it.text("status") == "failed" }}"), stars, actions)
    }
    Table(listOf("الاسم" to 110.dp, "الرقم" to 120.dp, "العنوان" to 150.dp, "الطلبات" to 70.dp, "اتسلم" to 70.dp, "فشل" to 60.dp,
        "تقييم المدير" to 150.dp, "الإجراء" to 260.dp), rows)
}

@Composable
fun ManagerDiscounts(products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    var cat by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var percent by remember { mutableStateOf("") }
    fun apply(p: DocumentSnapshot, v: Double?) {
        val data = if (v == null) mapOf("discountActive" to false) else mapOf("discountActive" to true,
            "discountType" to "percentage", "discountValue" to v, "discountStartAt" to null, "discountEndAt" to null)
        p.reference.update(data).addOnSuccessListener { chosen = null; percent = "" }
            .addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    chosen?.let { p ->
        AlertDialog(onDismissRequest = { chosen = null }, title = { Text("🏷️ ${p.text("name")}") },
            text = {
                Column {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(10, 20, 30, 50).forEach { v -> FilterChip(percent == "$v", { percent = "$v" }, { Text("$v%") }, Modifier.padding(3.dp)) }
                    }
                    Field(percent, "نسبة تانية %") { percent = it }
                }
            },
            confirmButton = { TextButton({
                val v = percent.toDoubleOrNull()
                if (v != null && v > 0 && v < 100) apply(p, v) else c.toast("اكتب نسبة صحيحة")
            }) { Text("تفعيل") } },
            dismissButton = { TextButton({ apply(p, null) }) { Text("إيقاف الخصم", color = Red) } })
    }
    Column {
        Text("🔥 خصومات المتجر", fontSize = 22.sp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(cat == "", { cat = "" }, { Text("الكل") }, Modifier.padding(3.dp))
            Store.categories.forEach { k -> FilterChip(cat == k.id, { cat = k.id }, { Text(k.name) }, Modifier.padding(3.dp)) }
        }
        products.filter { cat == "" || it.text("categoryId") == cat }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { p ->
                    val on = p.getBoolean("discountActive") == true
                    val price = p.num("price")
                    Card(Modifier.weight(1f).padding(5.dp).clickable { chosen = p }, shape = RoundedCornerShape(18.dp)) {
                        Box {
                            AsyncImage(p.text("imageUrl").ifEmpty { p.text("image") }, null,
                                Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
                            if (on) Text("-${p.text("discountValue")}%", Modifier.padding(8.dp).clip(RoundedCornerShape(10.dp))
                                .background(Red).padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White)
                        }
                        Column(Modifier.padding(8.dp)) {
                            Text(p.text("name"), maxLines = 1)
                            if (on && p.text("discountType") != "fixed") {
                                Text("${"%.2f".format(price * (1 - p.num("discountValue") / 100))} ج.م", color = Red, fontSize = 17.sp)
                                Text("$price ج.م", textDecoration = TextDecoration.LineThrough, fontSize = 12.sp)
                            } else Text("$price ج.م", fontSize = 17.sp)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ManagerAds(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    var editing by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    fun reset() { editing = null; title = ""; hours = ""; image = null; busy = false }
    fun fail(text: String?) { busy = false; c.toast("تعذر الحفظ: $text") }
    fun save(url: String?, h: Long?) {
        val data = mutableMapOf<String, Any>("title" to title.trim(), "active" to true)
        if (url != null) data["image"] = url
        if (h != null) {
            data["endAt"] = com.google.firebase.Timestamp(Date(System.currentTimeMillis() + h * 3600000))
            data["createdAt"] = FieldValue.serverTimestamp()
        }
        val ref = editing?.reference ?: db.collection("ads").document()
        ref.set(data, SetOptions.merge()).addOnSuccessListener { reset(); c.toast("اتحفظ") }.addOnFailureListener { fail(it.message) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (editing == null) "📢 إعلان جديد" else "✏️ تعديل الإعلان", fontSize = 20.sp)
        Field(title, "الرسالة اللي على الصورة") { title = it }
        Field(hours, if (editing == null) "مدة العرض بالساعات" else "مدة جديدة بالساعات (سيبها فاضية لو زي ما هي)") { hours = it }
        Big(if (image == null) "📷 صورة الإعلان" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        image?.let { AsyncImage(it, null, Modifier.fillMaxWidth().height(160.dp)) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val h = hours.toLongOrNull()?.takeIf { it in 1..8760 }
            val uri = image
            if (title.isBlank() || (hours.isNotBlank() && h == null) || (editing == null && (h == null || uri == null)))
                c.toast("كمّل الرسالة والمدة والصورة")
            else if (uri == null) { busy = true; save(null, h) }
            else {
                busy = true
                auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                    scope.launch {
                        try {
                            val url = withContext(Dispatchers.IO) {
                                upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                    c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                            }
                            save(url, h)
                        } catch (e: Exception) { fail(e.message) }
                    }
                }.addOnFailureListener { fail(it.message) }
            }
        }) { Text(if (busy) "جاري الحفظ..." else "💾 حفظ الإعلان") }
        if (editing != null) OutlinedButton({ reset() }, Modifier.fillMaxWidth()) { Text("إلغاء التعديل") }
        list.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                AsyncImage(d.text("image"), null, Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
                Column(Modifier.padding(10.dp)) {
                    val end = d.getTimestamp("endAt")?.toDate()
                    Text(d.text("title"))
                    Text(if (end != null && end.after(Date())) "🟢 شغال" else "🔴 انتهى")
                    Row {
                        TextButton({ editing = d; title = d.text("title"); hours = ""; image = null }) { Text("✏️ تعديل") }
                        ConfirmButton("🗑️ حذف", "تحذف الإعلان؟") { d.reference.delete().addOnFailureListener { fail(it.message) } }
                    }
                }
            }
        }
    }
}

// التحكم في القوائم والنصوص
@Composable
fun DesignMenus(save: (Map<String, Any>) -> Unit) {
    val c = LocalContext.current
    fun toggle(key: String, show: Boolean) = save(mapOf("hidden" to if (show) Config.hidden - key else Config.hidden + key))

    @Composable
    fun Item(key: String, label: String, icon: String) {
        var name by remember(Config.texts[key]) { mutableStateOf(Config.t(key, label)) }
        var pic by remember(Config.texts["icon:$key"]) { mutableStateOf(Config.t("icon:$key", icon)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(pic, { pic = it }, Modifier.width(68.dp), singleLine = true)
            OutlinedTextField(name, { name = it }, Modifier.weight(1f), singleLine = true)
            TextButton({ save(mapOf("texts" to mapOf(key to name.trim(), "icon:$key" to pic.trim()))) }) { Text("حفظ") }
            if (key != "tab:admin" && key != "tab:settings") Switch(Config.shows(key), { toggle(key, it) })
        }
    }

    Text("📱 القائمة السفلية", fontSize = 18.sp)
    listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "الأقسام", "🗂️"), Triple("favs", "المفضلة", "♡"),
        Triple("cart", "السلة", "🛒"), Triple("admin", "الإدارة", "🛠️"), Triple("settings", "الإعدادات", "⚙️"))
        .forEach { (r, t, i) -> Item("tab:$r", t, i) }
    Text("⬆️ القائمة العلوية", fontSize = 18.sp)
    listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "كل الأقسام", "🗂️"), Triple("all", "المنتجات", "🛍️"),
        Triple("food", "المطاعم", "🍽️"), Triple("orders", "طلباتي", "📦"))
        .forEach { (r, t, i) -> Item("top:$r", t, i) }

    Text("➕ إضافة زرار للقائمة العلوية", fontSize = 18.sp)
    var title by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("⭐") }
    var route by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    Field(title, "اسم الزرار") { title = it }
    Field(icon, "الأيقونة (إيموجي)") { icon = it }
    Text("يفتح قسم:")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Store.categories.forEach { k -> FilterChip(route == "cat/${k.id}", { route = "cat/${k.id}"; url = "" }, { Text(k.name) }, Modifier.padding(3.dp)) }
    }
    Field(url, "أو رابط يبدأ بـ https://") { url = it; route = "" }
    Big("إضافة الزرار") {
        val target = url.trim().ifEmpty { route }
        if (title.isBlank() || !(target.startsWith("https://") || target.startsWith("cat/"))) c.toast("اكتب الاسم واختار قسم أو رابط")
        else {
            save(mapOf("links" to Config.links + mapOf("title" to title.trim(), "icon" to icon.trim(), "route" to target)))
            title = ""; url = ""; route = ""
        }
    }
    Config.links.forEach { l ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${l["icon"]} ${l["title"]}", Modifier.weight(1f))
            TextButton({ save(mapOf("links" to Config.links - l)) }) { Text("حذف", color = Red) }
        }
    }

    Text("👁️ إظهار وإخفاء", fontSize = 18.sp)
    listOf("search" to "البحث", "ai" to "المساعد الذكي", "chat" to "زر المحادثة").forEach { (k, t) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t, Modifier.weight(1f))
            Switch(Config.shows(k), { toggle(k, it) })
        }
    }

    Text("✏️ نصوص المتجر", fontSize = 18.sp)
    listOf("products" to "عنوان المنتجات", "offers" to "عنوان العروض", "bannerButton" to "زر البانر",
        "foodButton" to "زر المأكولات", "footerTitle" to "عنوان أسفل الصفحة", "copyright" to "سطر الحقوق",
        "splash" to "سطر شاشة الافتتاح").forEach { (k, label) ->
        var v by remember(Config.texts[k]) { mutableStateOf(Config.t(k, "")) }
        Field(v, "$label (فاضي = الأصلي)") { v = it }
        TextButton({ save(mapOf("texts" to mapOf(k to v.trim()))) }) { Text("حفظ $label") }
    }
}package com.souqelgomaa.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Red = Color(0xFFD32F2F)

@Composable
fun ConfirmButton(label: String, question: String, action: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text(question) },
        confirmButton = { TextButton({ ask = false; action() }) { Text("تأكيد", color = Red) } },
        dismissButton = { TextButton({ ask = false }) { Text("رجوع") } })
    TextButton({ ask = true }) { Text(label, color = Red) }
}

// جدول بيتسحب يمين وشمال
@Composable
fun Table(head: List<Pair<String, Dp>>, rows: List<List<@Composable () -> Unit>>) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.background(Green)) {
            head.forEach { (t, w) -> Text(t, Modifier.width(w).padding(8.dp), color = Color.White) }
        }
        rows.forEachIndexed { i, row ->
            Row(Modifier.background(if (i % 2 == 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically) {
                row.forEachIndexed { j, cell -> Box(Modifier.width(head[j].second).padding(8.dp)) { cell() } }
            }
            HorizontalDivider()
        }
    }
    if (rows.isEmpty()) Text("مفيش بيانات لسه", Modifier.padding(16.dp))
}

private fun cell(text: String): @Composable () -> Unit = { Text(text, fontSize = 13.sp) }

@Composable
fun ManagerCustomers(customers: List<DocumentSnapshot>, staff: List<DocumentSnapshot>,
                     couriers: List<DocumentSnapshot>, orders: List<DocumentSnapshot>, q: String = "") {
    val ids = (customers + staff + couriers).map { it.id }.distinct().filter { id ->
        matches(q, (customers + staff + couriers).filter { it.id == id }
            .joinToString(" ") { "${it.text("name")} ${it.text("email")} ${it.text("phone")}" })
    }
    Table(listOf("الاسم" to 120.dp, "الإيميل" to 190.dp, "التليفون" to 120.dp, "النوع" to 80.dp), ids.map<String, List<@Composable () -> Unit>> { id ->
        val docs = listOfNotNull(customers.find { it.id == id }, staff.find { it.id == id }, couriers.find { it.id == id })
        fun first(key: String) = docs.map { it.text(key) }.firstOrNull { it.isNotBlank() }.orEmpty()
        val kind = when {
            id == ADMIN_ID -> "المدير"
            staff.any { it.id == id && it.text("role") == "merchant" && it.text("status") == "approved" } -> "تاجر"
            couriers.any { it.id == id && it.text("status") == "approved" } -> "مندوب"
            else -> "عميل"
        }
        val phone = first("phone").ifBlank { orders.firstOrNull { it.text("userId") == id }?.text("phone").orEmpty() }
        listOf(cell(first("name")), cell(first("email")), cell(phone), cell(kind))
    })
}

@Composable
fun MerchantTable(staff: List<DocumentSnapshot>, products: List<DocumentSnapshot>, orders: List<DocumentSnapshot>,
                  q: String, fail: (Exception) -> Unit, report: (String) -> Unit) {
    val c = LocalContext.current
    val rates = liveDocs("tableRates") { db.collection("merchants") }.associate { it.id to it.num("commission") }
    Text("🏪 التجار", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    val shops = staff.filter { it.text("role") == "merchant" &&
        matches(q, it.text("storeName"), it.text("name"), it.text("phone")) }.sortedBy { it.text("status") != "pending" }
    val rows = shops.map<DocumentSnapshot, List<@Composable () -> Unit>> { s ->
        val id = s.id
        // عدد القطع المباعة في الأوردرات اللي اتسلمت
        val sold = orders.filter { it.text("status") == "delivered" }.sumOf { o ->
            (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().filter { it["merchantId"] == id }
                .sumOf { it["qty"]?.toString()?.toDoubleOrNull() ?: 0.0 }
        }
        val state = mapOf("pending" to "⏳ مستني", "approved" to "✅ شغال", "rejected" to "⛔ موقوف")[s.text("status")].orEmpty()
        val open: @Composable () -> Unit = {
            TextButton({ report(id) }) { Text("📄 " + s.text("storeName").ifEmpty { s.text("name") }) }
        }
        val commission: @Composable () -> Unit = {
            val rate = rates[id] ?: 0.0
            var input by remember(id, rate) { mutableStateOf(amount(rate)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.width(80.dp), singleLine = true, suffix = { Text("%") })
                TextButton({
                    val v = input.toDoubleOrNull()
                    if (v == null || v < 0 || v > 100) c.toast("نسبة غير صحيحة")
                    else db.collection("merchants").document(id)
                        .set(mapOf("name" to s.text("name"), "commission" to v), com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener { c.toast("اتحفظت العمولة") }.addOnFailureListener(fail)
                }) { Text("💾") }
            }
        }
        val actions: @Composable () -> Unit = {
            Row {
                if (s.text("status") != "approved") TextButton({ s.reference.update("status", "approved").addOnFailureListener(fail) }) { Text("تفعيل") }
                if (s.text("status") != "rejected") TextButton({ s.reference.update("status", "rejected").addOnFailureListener(fail) }) { Text("إيقاف") }
                ConfirmButton("🗑️ مسح", "تمسح بيانات التاجر ${s.text("name")}؟") { s.reference.delete().addOnFailureListener(fail) }
            }
        }
        listOf(open, cell("${products.count { it.text("merchantId") == id }}"), cell(amount(sold)), commission,
            cell(s.text("name")), cell(s.text("phone")), cell(state), actions)
    }
    Table(listOf("المتجر" to 150.dp, "المنتجات" to 80.dp, "المبيعات" to 80.dp, "العمولة" to 160.dp,
        "التاجر" to 110.dp, "التليفون" to 120.dp, "الحالة" to 90.dp, "الإجراء" to 260.dp), rows)
}

@Composable
fun CourierTable(couriers: List<DocumentSnapshot>, orders: List<DocumentSnapshot>, fail: (Exception) -> Unit) {
    Text("🛵 المناديب", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    val rows = couriers.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L }.map { m ->
        val stars: @Composable () -> Unit = {
            Row {
                (1..5).forEach { s ->
                    Text(if (s <= m.num("rating")) "★" else "☆", Modifier.clickable {
                        m.reference.update("rating", s).addOnFailureListener(fail)
                    }.padding(2.dp), color = Gold, fontSize = 22.sp)
                }
            }
        }
        val actions: @Composable () -> Unit = {
            Row {
                if (m.text("status") != "approved") TextButton({ m.reference.update("status", "approved").addOnFailureListener(fail) }) { Text("قبول") }
                if (m.text("status") != "rejected") TextButton({ m.reference.update("status", "rejected").addOnFailureListener(fail) }) {
                    Text(if (m.text("status") == "approved") "إيقاف" else "رفض", color = Red)
                }
                ConfirmButton("🗑️ مسح", "تمسح بيانات المندوب ${m.text("name")}؟") { m.reference.delete().addOnFailureListener(fail) }
            }
        }
        listOf(cell(m.text("name")), cell(m.text("phone")), cell(m.text("address")),
            cell("${orders.count { it.text("courierId") == m.id }}"),
            cell("${orders.count { it.text("courierId") == m.id && it.text("status") == "delivered" }}"),
            cell("${orders.count { it.text("courierId") == m.id && it.text("status") == "failed" }}"), stars, actions)
    }
    Table(listOf("الاسم" to 110.dp, "الرقم" to 120.dp, "العنوان" to 150.dp, "الطلبات" to 70.dp, "اتسلم" to 70.dp, "فشل" to 60.dp,
        "تقييم المدير" to 150.dp, "الإجراء" to 260.dp), rows)
}

@Composable
fun ManagerDiscounts(products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    var cat by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var percent by remember { mutableStateOf("") }
    fun apply(p: DocumentSnapshot, v: Double?) {
        val data = if (v == null) mapOf("discountActive" to false) else mapOf("discountActive" to true,
            "discountType" to "percentage", "discountValue" to v, "discountStartAt" to null, "discountEndAt" to null)
        p.reference.update(data).addOnSuccessListener { chosen = null; percent = "" }
            .addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    chosen?.let { p ->
        AlertDialog(onDismissRequest = { chosen = null }, title = { Text("🏷️ ${p.text("name")}") },
            text = {
                Column {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(10, 20, 30, 50).forEach { v -> FilterChip(percent == "$v", { percent = "$v" }, { Text("$v%") }, Modifier.padding(3.dp)) }
                    }
                    Field(percent, "نسبة تانية %") { percent = it }
                }
            },
            confirmButton = { TextButton({
                val v = percent.toDoubleOrNull()
                if (v != null && v > 0 && v < 100) apply(p, v) else c.toast("اكتب نسبة صحيحة")
            }) { Text("تفعيل") } },
            dismissButton = { TextButton({ apply(p, null) }) { Text("إيقاف الخصم", color = Red) } })
    }
    Column {
        Text("🔥 خصومات المتجر", fontSize = 22.sp)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(cat == "", { cat = "" }, { Text("الكل") }, Modifier.padding(3.dp))
            Store.categories.forEach { k -> FilterChip(cat == k.id, { cat = k.id }, { Text(k.name) }, Modifier.padding(3.dp)) }
        }
        products.filter { cat == "" || it.text("categoryId") == cat }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { p ->
                    val on = p.getBoolean("discountActive") == true
                    val price = p.num("price")
                    Card(Modifier.weight(1f).padding(5.dp).clickable { chosen = p }, shape = RoundedCornerShape(18.dp)) {
                        Box {
                            AsyncImage(p.text("imageUrl").ifEmpty { p.text("image") }, null,
                                Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
                            if (on) Text("-${p.text("discountValue")}%", Modifier.padding(8.dp).clip(RoundedCornerShape(10.dp))
                                .background(Red).padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White)
                        }
                        Column(Modifier.padding(8.dp)) {
                            Text(p.text("name"), maxLines = 1)
                            if (on && p.text("discountType") != "fixed") {
                                Text("${"%.2f".format(price * (1 - p.num("discountValue") / 100))} ج.م", color = Red, fontSize = 17.sp)
                                Text("$price ج.م", textDecoration = TextDecoration.LineThrough, fontSize = 12.sp)
                            } else Text("$price ج.م", fontSize = 17.sp)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ManagerAds(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    var editing by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    fun reset() { editing = null; title = ""; hours = ""; image = null; busy = false }
    fun fail(text: String?) { busy = false; c.toast("تعذر الحفظ: $text") }
    fun save(url: String?, h: Long?) {
        val data = mutableMapOf<String, Any>("title" to title.trim(), "active" to true)
        if (url != null) data["image"] = url
        if (h != null) {
            data["endAt"] = com.google.firebase.Timestamp(Date(System.currentTimeMillis() + h * 3600000))
            data["createdAt"] = FieldValue.serverTimestamp()
        }
        val ref = editing?.reference ?: db.collection("ads").document()
        ref.set(data, SetOptions.merge()).addOnSuccessListener { reset(); c.toast("اتحفظ") }.addOnFailureListener { fail(it.message) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (editing == null) "📢 إعلان جديد" else "✏️ تعديل الإعلان", fontSize = 20.sp)
        Field(title, "الرسالة اللي على الصورة") { title = it }
        Field(hours, if (editing == null) "مدة العرض بالساعات" else "مدة جديدة بالساعات (سيبها فاضية لو زي ما هي)") { hours = it }
        Big(if (image == null) "📷 صورة الإعلان" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
        image?.let { AsyncImage(it, null, Modifier.fillMaxWidth().height(160.dp)) }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val h = hours.toLongOrNull()?.takeIf { it in 1..8760 }
            val uri = image
            if (title.isBlank() || (hours.isNotBlank() && h == null) || (editing == null && (h == null || uri == null)))
                c.toast("كمّل الرسالة والمدة والصورة")
            else if (uri == null) { busy = true; save(null, h) }
            else {
                busy = true
                auth.currentUser!!.getIdToken(false).addOnSuccessListener { t ->
                    scope.launch {
                        try {
                            val url = withContext(Dispatchers.IO) {
                                upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                                    c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                            }
                            save(url, h)
                        } catch (e: Exception) { fail(e.message) }
                    }
                }.addOnFailureListener { fail(it.message) }
            }
        }) { Text(if (busy) "جاري الحفظ..." else "💾 حفظ الإعلان") }
        if (editing != null) OutlinedButton({ reset() }, Modifier.fillMaxWidth()) { Text("إلغاء التعديل") }
        list.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                AsyncImage(d.text("image"), null, Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
                Column(Modifier.padding(10.dp)) {
                    val end = d.getTimestamp("endAt")?.toDate()
                    Text(d.text("title"))
                    Text(if (end != null && end.after(Date())) "🟢 شغال" else "🔴 انتهى")
                    Row {
                        TextButton({ editing = d; title = d.text("title"); hours = ""; image = null }) { Text("✏️ تعديل") }
                        ConfirmButton("🗑️ حذف", "تحذف الإعلان؟") { d.reference.delete().addOnFailureListener { fail(it.message) } }
                    }
                }
            }
        }
    }
}

// التحكم في القوائم والنصوص
@Composable
fun DesignMenus(save: (Map<String, Any>) -> Unit) {
    val c = LocalContext.current
    fun toggle(key: String, show: Boolean) = save(mapOf("hidden" to if (show) Config.hidden - key else Config.hidden + key))

    @Composable
    fun Item(key: String, label: String, icon: String) {
        var name by remember(Config.texts[key]) { mutableStateOf(Config.t(key, label)) }
        var pic by remember(Config.texts["icon:$key"]) { mutableStateOf(Config.t("icon:$key", icon)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(pic, { pic = it }, Modifier.width(68.dp), singleLine = true)
            OutlinedTextField(name, { name = it }, Modifier.weight(1f), singleLine = true)
            TextButton({ save(mapOf("texts" to mapOf(key to name.trim(), "icon:$key" to pic.trim()))) }) { Text("حفظ") }
            if (key != "tab:admin" && key != "tab:settings") Switch(Config.shows(key), { toggle(key, it) })
        }
    }

    Text("📱 القائمة السفلية", fontSize = 18.sp)
    listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "الأقسام", "🗂️"), Triple("favs", "المفضلة", "♡"),
        Triple("cart", "السلة", "🛒"), Triple("admin", "الإدارة", "🛠️"), Triple("settings", "الإعدادات", "⚙️"))
        .forEach { (r, t, i) -> Item("tab:$r", t, i) }
    Text("⬆️ القائمة العلوية", fontSize = 18.sp)
    listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "كل الأقسام", "🗂️"), Triple("all", "المنتجات", "🛍️"),
        Triple("food", "المطاعم", "🍽️"), Triple("orders", "طلباتي", "📦"))
        .forEach { (r, t, i) -> Item("top:$r", t, i) }

    Text("➕ إضافة زرار للقائمة العلوية", fontSize = 18.sp)
    var title by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("⭐") }
    var route by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    Field(title, "اسم الزرار") { title = it }
    Field(icon, "الأيقونة (إيموجي)") { icon = it }
    Text("يفتح قسم:")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        Store.categories.forEach { k -> FilterChip(route == "cat/${k.id}", { route = "cat/${k.id}"; url = "" }, { Text(k.name) }, Modifier.padding(3.dp)) }
    }
    Field(url, "أو رابط يبدأ بـ https://") { url = it; route = "" }
    Big("إضافة الزرار") {
        val target = url.trim().ifEmpty { route }
        if (title.isBlank() || !(target.startsWith("https://") || target.startsWith("cat/"))) c.toast("اكتب الاسم واختار قسم أو رابط")
        else {
            save(mapOf("links" to Config.links + mapOf("title" to title.trim(), "icon" to icon.trim(), "route" to target)))
            title = ""; url = ""; route = ""
        }
    }
    Config.links.forEach { l ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${l["icon"]} ${l["title"]}", Modifier.weight(1f))
            TextButton({ save(mapOf("links" to Config.links - l)) }) { Text("حذف", color = Red) }
        }
    }

    Text("👁️ إظهار وإخفاء", fontSize = 18.sp)
    listOf("search" to "البحث", "ai" to "المساعد الذكي", "chat" to "زر المحادثة").forEach { (k, t) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t, Modifier.weight(1f))
            Switch(Config.shows(k), { toggle(k, it) })
        }
    }

    Text("✏️ نصوص المتجر", fontSize = 18.sp)
    listOf("products" to "عنوان المنتجات", "offers" to "عنوان العروض", "bannerButton" to "زر البانر",
        "foodButton" to "زر المأكولات", "footerTitle" to "عنوان أسفل الصفحة", "copyright" to "سطر الحقوق",
        "splash" to "سطر شاشة الافتتاح").forEach { (k, label) ->
        var v by remember(Config.texts[k]) { mutableStateOf(Config.t(k, "")) }
        Field(v, "$label (فاضي = الأصلي)") { v = it }
        TextButton({ save(mapOf("texts" to mapOf(k to v.trim()))) }) { Text("حفظ $label") }
    }
}