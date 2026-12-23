@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private fun courierEmail(phone: String) = "${phone.filter { it.isDigit() }}@courier.souqelgomaa.app"

object Prefs {
    private var store: android.content.SharedPreferences? = null
    var muteAlerts by mutableStateOf(false)
    var muteMessages by mutableStateOf(false)
    fun start(c: Context) {
        val p = c.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        store = p
        dark = p.getBoolean("dark", false)
        muteAlerts = p.getBoolean("muteAlerts", false)
        muteMessages = p.getBoolean("muteMessages", false)
    }
    fun save() {
        store?.edit()?.putBoolean("dark", dark)?.putBoolean("muteAlerts", muteAlerts)
            ?.putBoolean("muteMessages", muteMessages)?.apply()
    }
}

@Composable
fun Secret(value: String, label: String, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(), singleLine = true)

@Composable
fun CourierLogin(done: () -> Unit) {
    val c = LocalContext.current
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🛵 دخول المندوب")
        Field(phone, "رقم الموبايل") { phone = it }
        Secret(pass, "كلمة المرور") { pass = it }
        Big(if (busy) "جاري الدخول..." else "دخول") {
            if (!busy) {
                if (phone.length < 8 || pass.length < 6) c.toast("اكتب الموبايل وكلمة المرور")
                else {
                    busy = true
                    auth.signInWithEmailAndPassword(courierEmail(phone), pass).addOnCompleteListener {
                        busy = false
                        if (it.isSuccessful) done() else c.toast("الموبايل أو كلمة المرور غلط")
                    }
                }
            }
        }
        Text("الحساب بيعمله المدير من قسم المناديب.")
    }
}

// بيتستخدم من لوحة المدير: بيعمل حساب المندوب من غير ما يخرج المدير
@Composable
fun CreateCourier() {
    val c = LocalContext.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("➕ حساب مندوب جديد")
        Field(name, "اسم المندوب") { name = it }
        Field(phone, "رقم الموبايل") { phone = it }
        Secret(pass, "كلمة المرور (6 على الأقل)") { pass = it }
        Big(if (busy) "جاري الحفظ..." else "إنشاء الحساب") {
            if (busy) return@Big
            if (name.length < 2 || phone.length < 8 || pass.length < 6) { c.toast("كمّل البيانات"); return@Big }
            busy = true
            val ctx = FirebaseApp.getInstance().applicationContext
            val creator = FirebaseApp.getApps(ctx).find { it.name == "creator" }
                ?: FirebaseApp.initializeApp(ctx, FirebaseApp.getInstance().options, "creator")
            val make = FirebaseAuth.getInstance(creator)
            make.createUserWithEmailAndPassword(courierEmail(phone), pass).addOnSuccessListener { r ->
                val user = r.user!!
                FirebaseFirestore.getInstance(staffApp()).collection("couriers").document(user.uid).set(mapOf(
                    "name" to name.trim(), "phone" to phone.trim(), "address" to "", "status" to "approved",
                    "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { make.signOut(); busy = false; name = ""; phone = ""; pass = ""; c.toast("اتعمل الحساب") }
                    .addOnFailureListener { user.delete(); busy = false; c.toast("تعذر الحفظ: ${it.message}") }
            }.addOnFailureListener { busy = false; c.toast("تعذر: الرقم مسجل قبل كده أو مفيش إنترنت") }
        }
    }
}

private fun photoData(c: Context, uri: Uri): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 400) sample *= 2
    val bitmap = c.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return ""
    val out = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

@Composable
fun ProfileSettings() {
    val c = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("كتم الإشعارات", Modifier.weight(1f))
        Switch(Prefs.muteAlerts, { Prefs.muteAlerts = it; Prefs.save() })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("كتم الرسائل", Modifier.weight(1f))
        Switch(Prefs.muteMessages, { Prefs.muteMessages = it; Prefs.save() })
    }
    val user = auth.currentUser ?: return
    var name by remember { mutableStateOf(user.displayName.orEmpty()) }
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }
    val doc = db.collection("customers").document(user.uid)
    DisposableEffect(user.uid) {
        val l = doc.addSnapshotListener { s, _ -> photo = s?.getString("photo").orEmpty() }
        onDispose { l.remove() }
    }
    val image = remember(photo) {
        if (photo.isEmpty()) null else Base64.decode(photo, Base64.DEFAULT)
            .let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) doc.set(mapOf("photo" to photoData(c, uri)), SetOptions.merge())
            .addOnSuccessListener { c.toast("اتحفظت الصورة") }.addOnFailureListener { c.toast("تعذر الحفظ") }
    }
    image?.let { Image(it, "صورتي", Modifier.size(96.dp).clip(androidx.compose.foundation.shape.CircleShape), contentScale = ContentScale.Crop) }
    Big("📷 صورة شخصية من الموبايل") { pick.launch("image/*") }
    Field(name, "الاسم") { name = it }
    Big("حفظ الاسم") {
        if (name.trim().length >= 2) {
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())
            doc.set(mapOf("name" to name.trim()), SetOptions.merge()).addOnSuccessListener { c.toast("اتحفظ") }
        }
    }
    Secret(old, "كلمة المرور الحالية") { old = it }
    Secret(new, "كلمة المرور الجديدة") { new = it }
    Big("تغيير كلمة المرور") {
        val email = user.email
        if (email == null || old.isEmpty() || new.length < 6) c.toast("اكتب الحالية، والجديدة 6 على الأقل")
        else user.reauthenticate(com.google.firebase.auth.EmailAuthProvider.getCredential(email, old)).addOnSuccessListener {
            user.updatePassword(new).addOnSuccessListener { old = ""; new = ""; c.toast("اتغيرت كلمة المرور") }
                .addOnFailureListener { c.toast("تعذر التغيير") }
        }.addOnFailureListener { c.toast("كلمة المرور الحالية غلط (حسابات جوجل بتغيّرها من جوجل)") }
    }
}
