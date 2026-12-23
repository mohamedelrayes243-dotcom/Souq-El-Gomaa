@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    val d = doc ?: return Text("جاري التحميل...", Modifier.padding(24.dp))
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    when {
        !d.exists() -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("طلب انضمام: $title")
            Field(name, "الاسم") { name = it }
            Field(phone, "الموبايل") { phone = it }
            Big("إرسال للمدير") {
                if (name.trim().length < 2 || phone.trim().length < 8) c.toast("كمّل البيانات")
                else db.collection("staff").document(uid).set(mapOf("role" to role, "name" to name.trim(),
                    "phone" to phone.trim(), "email" to (auth.currentUser?.email ?: ""), "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp()))
                    .addOnFailureListener { c.toast("تعذر الإرسال: ${it.message}") }
            }
        }
        d.text("role") != role -> Text("الحساب ده مسجل بدور تاني", Modifier.padding(24.dp))
        d.text("status") == "pending" -> Text("⏳ طلبك مستني موافقة المدير", Modifier.padding(24.dp))
        d.text("status") != "approved" -> Text("الحساب مرفوض أو موقوف", Modifier.padding(24.dp))
        else -> content(uid, d.text("name"), d.text("phone"))
    }
}

private fun imageData(c: Context, uri: Uri): String {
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
    var f by remember { mutableStateOf(List(4) { "" }) }
    var category by remember { mutableStateOf<Category?>(null) }
    var image by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }
    fun send(type: String, productId: String, name: String, data: Map<String, Any>, done: () -> Unit = {}) {
        db.collection("requests").add(mapOf("type" to type, "status" to "pending", "merchantId" to uid,
            "merchantName" to merchant, "productId" to productId, "productName" to name, "data" to data,
            "createdAt" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { c.toast("اتبعت للمدير"); done() }
            .addOnFailureListener { busy = false; c.toast("تعذر الإرسال: ${it.message}") }
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("➕ إضافة منتج", style = MaterialTheme.typography.titleLarge)
            listOf("اسم المنتج", "السعر", "الكمية", "الوصف").forEachIndexed { i, l ->
                Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Store.categories.forEach { k -> FilterChip(category?.id == k.id, { category = k }, { Text(k.name) }, Modifier.padding(2.dp)) }
            }
            Big(if (image == null) "📷 اختيار صورة" else "✅ تم اختيار الصورة") { pick.launch("image/*") }
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val price = f[1].toDoubleOrNull()
                val stock = f[2].toIntOrNull()
                val uri = image
                val cat = category
                if (f[0].isBlank() || price == null || stock == null || uri == null || cat == null) c.toast("كمّل البيانات والصورة")
                else runCatching { imageData(c, uri) }.onFailure { c.toast("تعذر قراءة الصورة") }.onSuccess { img ->
                    busy = true
                    send("add", "", f[0].trim(), mapOf("name" to f[0].trim(), "price" to price, "stock" to stock,
                        "description" to f[3], "categoryId" to cat.id, "categoryName" to cat.name, "imageData" to img)) {
                        f = List(4) { "" }; image = null; busy = false
                    }
                }
            }) { Text("إرسال للموافقة") }
        }
        item { Text("📦 منتجاتي", style = MaterialTheme.typography.titleLarge) }
        items(products, key = { it.id }) { p ->
            var percent by remember { mutableStateOf("") }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${p.text("name")} — ${p.text("price")} ج.م")
                    Field(percent, "نسبة العرض %") { percent = it }
                    Row {
                        TextButton({
                            val v = percent.toDoubleOrNull()
                            if (v != null && v > 0 && v < 100) send("discount", p.id, p.text("name"), mapOf("discountValue" to v)) { percent = "" }
                            else c.toast("اكتب نسبة صحيحة")
                        }) { Text("طلب عرض") }
                        TextButton({ send("delete", p.id, p.text("name"), emptyMap()) }) { Text("طلب إزالة") }
                    }
                }
            }
        }
        item { Text("📋 طلباتي للمدير", style = MaterialTheme.typography.titleLarge) }
        items(requests, key = { it.id }) { r ->
            val kind = mapOf("add" to "إضافة", "delete" to "إزالة", "discount" to "عرض")[r.text("type")]
            val state = mapOf("pending" to "⏳ مستني", "approved" to "✅ مقبول", "rejected" to "❌ مرفوض")[r.text("status")]
            Text("$kind: ${r.text("productName")} — $state")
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
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("🔔 طلبات متاحة (${open.size})", style = MaterialTheme.typography.titleLarge) }
        items(open, key = { "o" + it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${o.text("code")} — ${o.text("total")} ج.م")
                    Text(o.text("city"))
                    val state = sent[o.id]
                    if (state == null) Big("تقديم طلب توصيل") {
                        db.collection("deliveryRequests").document("${o.id}_$uid").set(mapOf("orderId" to o.id,
                            "orderCode" to o.text("code"), "agentId" to uid, "agentName" to agent, "phone" to phone,
                            "status" to "pending", "createdAt" to FieldValue.serverTimestamp()))
                            .addOnFailureListener { c.toast("تعذر الإرسال: ${it.message}") }
                    } else Text(if (state == "pending") "⏳ مستني موافقة المدير" else "❌ اترفض")
                }
            }
        }
        item { Text("🛵 طلباتي", style = MaterialTheme.typography.titleLarge) }
        items(mine, key = { "m" + it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${o.text("code")} — ${o.text("total")} ج.م")
                    Text("${o.text("name")} | ${o.text("phone")}")
                    Text("${o.text("city")} - ${o.text("address")}")
                    val status = o.text("status")
                    if (status == "delivered") Text("✅ تم التسليم")
                    else if (status != "cancelled") Row {
                        TextButton({ c.view("tel:${o.text("phone")}") }) { Text("اتصال") }
                        TextButton({ o.reference.update("status", "shipped") }) { Text("في الطريق") }
                        TextButton({ o.reference.update("status", "delivered") }) { Text("تم التسليم") }
                    }
                }
            }
        }
    }
}