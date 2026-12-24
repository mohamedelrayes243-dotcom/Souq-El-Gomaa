package com.souqelgomaa.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

fun staffEmail(kind: String, phone: String) = "${phone.filter { it.isDigit() }}@$kind.souqelgomaa.app"

// بيعمل الحساب من غير ما يخرج المدير. لو الرقم اتمسح قبل كده بيرجعه بنفس كلمة المرور
fun createStaffAccount(c: Context, kind: String, phone: String, pass: String, collection: String,
                       data: Map<String, Any>, done: (Boolean) -> Unit) {
    val ctx = FirebaseApp.getInstance().applicationContext
    val app = FirebaseApp.getApps(ctx).find { it.name == "creator" }
        ?: FirebaseApp.initializeApp(ctx, FirebaseApp.getInstance().options, "creator")
    val make = FirebaseAuth.getInstance(app)
    val email = staffEmail(kind, phone)
    fun save(uid: String) {
        db.collection(collection).document(uid).set(data)
            .addOnSuccessListener { make.signOut(); c.toast("اتعمل الحساب"); done(true) }
            .addOnFailureListener { make.signOut(); c.toast("تعذر الحفظ: ${it.message}"); done(false) }
    }
    make.createUserWithEmailAndPassword(email, pass).addOnSuccessListener { save(it.user!!.uid) }
        .addOnFailureListener {
            make.signInWithEmailAndPassword(email, pass).addOnSuccessListener { save(it.user!!.uid) }
                .addOnFailureListener { c.toast("الرقم مسجل بكلمة مرور تانية، أو مفيش إنترنت"); done(false) }
        }
}

@Composable
fun CreateMerchant() {
    val c = LocalContext.current
    var name by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("➕ حساب تاجر جديد")
        Field(name, "اسم التاجر") { name = it }
        Field(shop, "اسم المتجر") { shop = it }
        Field(phone, "رقم الموبايل") { phone = it }
        Secret(pass, "كلمة المرور (6 على الأقل)") { pass = it }
        Text("صلاحياته: يطلب إضافة أو إزالة منتج أو خصم، ومفيش حاجة تتنفذ غير بموافقتك.")
        Big(if (busy) "جاري الحفظ..." else "إنشاء حساب التاجر") {
            if (busy) return@Big
            if (name.trim().length < 2 || shop.isBlank() || phone.length < 8 || pass.length < 6) c.toast("كمّل البيانات")
            else {
                busy = true
                createStaffAccount(c, "merchant", phone, pass, "staff", mapOf("role" to "merchant", "name" to name.trim(),
                    "storeName" to shop.trim(), "phone" to phone.trim(), "status" to "approved",
                    "createdAt" to FieldValue.serverTimestamp())) { ok ->
                    busy = false
                    if (ok) { name = ""; shop = ""; phone = ""; pass = "" }
                }
            }
        }
    }
}

// تنبيهات المدير: كلها جوه أيقونة الإشعارات
@Composable
fun AdminAlerts(openPanel: () -> Unit) {
    var orders by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var couriers by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val a = db.collection("orders").whereEqualTo("status", "pending")
            .addSnapshotListener { s, _ -> if (s != null) orders = s.documents }
        val b = db.collection("couriers").addSnapshotListener { s, _ -> if (s != null) couriers = s.documents }
        onDispose { a.remove(); b.remove() }
    }
    val waiting = adminPending()
    val c = LocalContext.current
    if (waiting > 0 && "wait_$waiting" !in Seen.hidden) {
        Big("🔔 $waiting حاجة مستنية موافقتك — افتح الإدارة", openPanel)
        TextButton({ Seen.hide(c, "wait_$waiting") }) { Text("🗑️ مسح التنبيه") }
    }
    LateOrders(orders, couriers)
}