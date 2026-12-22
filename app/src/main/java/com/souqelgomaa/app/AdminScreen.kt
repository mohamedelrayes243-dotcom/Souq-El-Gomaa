@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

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

private const val ADMIN = "yhYwjrlNYQWkO4nFvbBmhHS0E1u1"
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
    val tabs = listOf("الإحصائيات", "الطلبات", "المخزون", "العملاء", "الإشعارات", "➕ منتج")
    var tab by remember { mutableStateOf(0) }
    var data by remember { mutableStateOf(mapOf<String, List<DocumentSnapshot>>()) }
    DisposableEffect(Unit) {
        val listeners = listOf("orders", "products", "customers").map { name ->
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

    Column {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            tabs.forEachIndexed { i, t -> FilterChip(tab == i, { tab = i }, { Text(t) }, Modifier.padding(4.dp)) }
        }
        LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                5 -> item { AddProduct(auth, db) }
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
                    var stock by remember(p.text("stock")) { mutableStateOf(p.text("stock")) }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(p.text("name"))
                            Field(stock, "الكمية") { stock = it }
                            Row {
                                TextButton({ stock.toIntOrNull()?.let { n ->
                                    p.reference.update("stock", n).addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
                                } }) { Text("حفظ") }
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
                    Field(title, "العنوان") { title = it }
                    Field(body, "نص الإشعار") { body = it }
                    Big("إرسال لكل العملاء") {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            customers.forEach { notice(it.id, title, body).addOnFailureListener(::fail) }
                            c.toast("اتبعت لـ ${customers.size} عميل"); title = ""; body = ""
                        }
                    }
                }
            }
            item { Big("باقي الإدارة (منتجات، أقسام، كوبونات، تجار، موافقات)") { c.view(SITE + "admin.html") } }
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
    var f by remember { mutableStateOf(List(4) { "" }) }
    var category by remember { mutableStateOf<Category?>(null) }
    var image by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("اسم المنتج", "السعر", "الكمية", "الوصف").forEachIndexed { i, l ->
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
                                "description" to f[3], "categoryId" to cat.id, "categoryName" to cat.name,
                                "image" to url, "imageUrl" to url, "active" to true, "showOnHome" to true,
                                "discountActive" to false, "createdAt" to FieldValue.serverTimestamp())).addOnSuccessListener {
                                c.toast("اتضاف المنتج"); f = List(4) { "" }; image = null; busy = false
                            }.addOnFailureListener { busy = false; c.toast("تعذر الحفظ: ${it.message}") }
                        } catch (e: Exception) { busy = false; c.toast(e.message ?: "تعذر الرفع") }
                    }
                }.addOnFailureListener { busy = false; c.toast("سجل دخول المدير تاني") }
            }
        }) { Text(if (busy) "جاري الحفظ..." else "حفظ المنتج") }
    }
}
