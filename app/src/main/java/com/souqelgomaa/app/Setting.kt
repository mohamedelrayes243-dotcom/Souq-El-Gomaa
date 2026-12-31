package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.SetOptions

private val Ink = Color(0xFF10233F)
private val Soft = Color(0xFFFFEFA8)

@Composable
fun ThemeButton() {
    Box(Modifier.padding(4.dp).size(32.dp).clip(CircleShape).background(Color(0xFFEFF1F1))
        .clickable { Haptic.tap(); dark = !dark; Prefs.save() }, Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val r = size.minDimension / 2
            if (dark) {
                drawCircle(Ink, r * 0.45f)
                for (n in 0 until 8) {
                    val a = n * Math.PI / 4
                    val x = kotlin.math.cos(a).toFloat()
                    val y = kotlin.math.sin(a).toFloat()
                    drawLine(Ink, center + Offset(x * r * 0.7f, y * r * 0.7f), center + Offset(x * r, y * r), r * 0.18f)
                }
            } else {
                drawCircle(Ink, r * 0.85f)
                drawCircle(Color.White, r * 0.7f, center + Offset(r * 0.45f, -r * 0.35f))
            }
        }
    }
}

// الافتتاحية: صورة طولية وسلة بتتحرك مع التحميل
@Composable
fun Splash(progress: Float, online: Boolean = true) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0B5D3B)), Alignment.BottomCenter) {
        AsyncImage(Images.splash, Config.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        BoxWithConstraints(Modifier.navigationBarsPadding().padding(32.dp).fillMaxWidth()) {
            val move = (maxWidth - 36.dp) * progress
            if (!online) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(color = Gold, trackColor = Color.White)
                Text("حاول الاتصال بالإنترنت", Modifier.background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(50))
                    .padding(horizontal = 28.dp, vertical = 14.dp), color = Color(0xFF0B3D2E), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            } else Column {
                Icon(Icons.Filled.ShoppingCart, null, Modifier.offset(x = move).size(36.dp)
                    .scale(-1f, 1f), tint = Color.White)
                LinearProgressIndicator(progress = { progress }, color = Gold, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}



@Composable
private fun newCount(kind: String): Int {
    val uid = auth.currentUser?.uid
    var n by remember(uid) { mutableStateOf(0) }
    DisposableEffect(uid) {
        val l = uid?.let { db.collection(kind).whereEqualTo("userId", it).addSnapshotListener { s, _ ->
            if (s != null) n = s.documents.count { d -> d.getBoolean("read") != true }
        } }
        onDispose { l?.remove() }
    }
    return n
}

@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }

@Composable
private fun Line(icon: ImageVector, text: String, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Text(text, Modifier.weight(1f).padding(horizontal = 8.dp))
        Text("‹")
    }

@Composable
private fun Toggle(text: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(on, change)
    }

@Composable
private fun RowScope.Box2(icon: String, text: String, count: Int = 0, onClick: () -> Unit) =
    Card(Modifier.weight(1f).height(76.dp).clickable { onClick() }, shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, Soft)) {
        Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Soft), Alignment.Center) { Text(icon, fontSize = 22.sp) }
            }
            Text(text, Modifier.padding(horizontal = 10.dp), fontWeight = FontWeight.Bold)
        }
    }

@Composable
fun SouqSettingsPage(go: (String) -> Unit) {
    val c = LocalContext.current
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(Unit) {
        val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    var about by remember { mutableStateOf(false) }
    if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("عن المتجر") },
        text = { Text(Config.about) }, confirmButton = { TextButton({ about = false }) { Text("إغلاق") } })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Settings, null)
            Text("الإعدادات", Modifier.padding(horizontal = 8.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (user == null) Section { Line(Icons.Filled.Person, "تسجيل الدخول") { go("me") } }
        else key(user!!.uid) { Profile() }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (userRole == "customer") Box2("📦", "طلباتي") { go("orders") }
            Box2("🔔", "الإشعارات", newCount("notifications")) { go("notifications") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box2("✉️", "الرسائل", newCount("messages")) { go("messages") }
            Box2("🔒", "كلمة السر") { if (user == null) go("me") else go("password") }
        }
        Section {
            Text("التفضيلات", fontWeight = FontWeight.Bold)
            Toggle("🌙 الوضع الليلي", dark) { dark = it; Prefs.save() }
            Toggle("🔕 كتم الإشعارات", Prefs.muteAlerts) { Prefs.muteAlerts = it; Prefs.save() }
            Toggle("💬 كتم الرسائل", Prefs.muteMessages) { Prefs.muteMessages = it; Prefs.save() }
        }
        Section {
            Text("الدعم والمساعدة", fontWeight = FontWeight.Bold)
            Line(Icons.Filled.Person, "حسابي") { go("me") }
            Line(Icons.Filled.Face, "🎧 تواصل مع المدير") { sheet = "chat" }
            Line(Icons.Filled.Info, "عن المتجر") { about = true }
        }
        if (user != null) Section { Line(Icons.Filled.ExitToApp, "تسجيل الخروج", Color(0xFFD32F2F)) { auth.signOut() } }
    }
}

@Composable
private fun Profile() {
    val c = LocalContext.current
    val user = auth.currentUser ?: return
    val doc = db.collection("customers").document(user.uid)
    var name by remember { mutableStateOf(user.displayName.orEmpty()) }
    var photo by remember { mutableStateOf("") }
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
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(Soft), Alignment.Center) {
                if (image != null) Image(image, "صورتي", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Filled.Person, null, tint = Ink)
            }
            Text(name, Modifier.padding(horizontal = 12.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("الاسم") }, singleLine = true)
        OutlinedButton({ pick.launch("image/*") }, Modifier.fillMaxWidth()) { Text("📷 صورة شخصية من الموبايل") }
        Button({
            if (name.trim().length >= 2) {
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build())
                doc.set(mapOf("name" to name.trim()), SetOptions.merge()).addOnSuccessListener { c.toast("اتحفظ") }
            }
        }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) { Text("✓ حفظ الاسم") }
    }
}

@Composable
fun PasswordPage() {
    val c = LocalContext.current
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🔒 تغيير كلمة المرور", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Secret(old, "كلمة المرور الحالية") { old = it }
        Secret(new, "كلمة المرور الجديدة") { new = it }
        Button({
            val user = auth.currentUser
            val email = user?.email
            if (user == null || email == null || old.isEmpty() || new.length < 6) c.toast("اكتب الحالية، والجديدة 6 على الأقل")
            else user.reauthenticate(EmailAuthProvider.getCredential(email, old)).addOnSuccessListener {
                user.updatePassword(new).addOnSuccessListener { c.toast("اتغيرت كلمة المرور") }
                    .addOnFailureListener { c.toast("تعذر التغيير") }
            }.addOnFailureListener { c.toast("كلمة المرور الحالية غلط (حسابات جوجل بتغيّرها من جوجل)") }
        }, Modifier.fillMaxWidth()) { Text("حفظ") }
    }
}