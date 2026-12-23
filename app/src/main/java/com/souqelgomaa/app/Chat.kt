package com.souqelgomaa.app

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private fun time(d: DocumentSnapshot) = d.getTimestamp("createdAt")?.toDate()?.time ?: Long.MAX_VALUE
fun lastMessage(thread: List<DocumentSnapshot>) = thread.maxByOrNull(::time)!!

@Composable
fun SouqSearch(value: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(value, onChange, Modifier.weight(1f), singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp), Alignment.CenterStart) {
                    if (value.isEmpty()) Text("🔍 ابحث في متجرك", fontSize = 13.sp, color = Color.Gray)
                    field()
                }
            })
        Spacer(Modifier.width(8.dp))
        VoiceButton(onChange)
    }
}

@Composable
fun ChatThread(store: FirebaseFirestore, userId: String, fromAdmin: Boolean, name: String) {
    val c = LocalContext.current
    var list by remember(userId) { mutableStateOf(listOf<DocumentSnapshot>()) }
    var text by remember { mutableStateOf("") }
    DisposableEffect(userId) {
        val l = store.collection("chats").whereEqualTo("userId", userId).addSnapshotListener { s, e ->
            if (s != null) list = s.documents.sortedBy(::time)
            if (e != null) c.toast("تعذر تحميل المحادثة")
        }
        onDispose { l.remove() }
    }
    val state = rememberLazyListState()
    LaunchedEffect(list.size) { if (list.isNotEmpty()) state.scrollToItem(list.lastIndex) }
    Column(Modifier.fillMaxWidth().height(380.dp).padding(6.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (list.isEmpty()) item { Text("اكتب رسالتك وهنرد عليك 👋") }
            items(list, key = { it.id }) { d ->
                val mine = (d.text("from") == "admin") == fromAdmin
                Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterStart else Alignment.CenterEnd) {
                    Text(d.text("text"), Modifier.widthIn(max = 240.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (mine) Color(0xFF006B4F) else MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                        color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(20.dp),
                placeholder = { Text("رسالتك") })
            TextButton({
                val t = text.trim()
                if (t.isNotEmpty()) {
                    text = ""
                    store.collection("chats").add(mapOf("userId" to userId, "from" to if (fromAdmin) "admin" else "customer",
                        "name" to name, "text" to t, "createdAt" to FieldValue.serverTimestamp()))
                        .addOnFailureListener { text = t; c.toast("تعذر الإرسال") }
                }
            }) { Text("إرسال") }
        }
    }
}

@Composable
fun SouqChat() {
    val user = auth.currentUser
    if (user == null) Text("سجّل دخول من «حسابي» عشان تكلم المدير", Modifier.padding(16.dp))
    else ChatThread(db, user.uid, false, user.displayName.orEmpty().ifBlank { user.email ?: "عميل" })
}

@Composable
fun ManagerChats(store: FirebaseFirestore) {
    var all by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var open by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        val l = store.collection("chats").addSnapshotListener { s, _ -> if (s != null) all = s.documents }
        onDispose { l.remove() }
    }
    val current = open
    if (current != null) Column {
        TextButton({ open = null }) { Text("← كل المحادثات") }
        ChatThread(store, current, true, "المدير")
    } else {
        val threads = all.groupBy { it.text("userId") }.toList().sortedByDescending { time(lastMessage(it.second)) }
        LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (threads.isEmpty()) item { Text("مفيش رسائل من العملاء") }
            items(threads, key = { it.first }) { (id, thread) ->
                val last = lastMessage(thread)
                val name = thread.firstOrNull { it.text("from") == "customer" }?.text("name") ?: "عميل"
                Card(Modifier.fillMaxWidth().clickable { open = id }) {
                    ListItem(leadingContent = { Text("👤", fontSize = 24.sp) }, headlineContent = { Text(name) },
                        supportingContent = { Text(last.text("text"), maxLines = 1) },
                        trailingContent = { if (last.text("from") == "customer") Badge(containerColor = Color(0xFFD32F2F)) })
                }
            }
        }
    }
}

@Composable
fun SouqSettingsPage(go: (String) -> Unit) {
    val c = LocalContext.current
    var about by remember { mutableStateOf(false) }
    if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("عن المتجر") },
        text = { Text(Config.about) },
        confirmButton = { TextButton({ about = false }) { Text("إغلاق") } })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("⚙️ الإعدادات", fontSize = 22.sp)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("الوضع الليلي", Modifier.weight(1f))
            Switch(dark, { dark = it; Prefs.save() })
        }
        ProfileSettings()
        Big("👤 حسابي وتسجيل الخروج") { go("me") }
        if (userRole == "customer") Big("📦 طلباتي") { go("orders") }
        Big("🔔 الإشعارات") { go("notifications") }
        Big("✉️ الرسائل") { go("messages") }
        Big("💬 تواصل مع المدير") { sheet = "chat" }
        Big("📞 خدمة العملاء: ${Config.phone}") { c.view("tel:${Config.phone}") }
        Big("🟢 واتساب") { c.view("https://wa.me/2${Config.whatsapp}") }
        Big("ℹ️ عن المتجر") { about = true }
        if (userRole == "customer") {
            var staffEntry by remember { mutableStateOf(false) }
            TextButton({ staffEntry = !staffEntry }) { Text("دخول الإدارة والتجار والمناديب") }
            if (staffEntry) {
                Big("👑 المدير") { go("admin_panel") }
                Big("🛍️ التاجر") { go("merchant") }
                Big("🛵 المندوب") { go("courier") }
            }
        }
        if (userRole == "admin") Big("🚪 خروج المدير") {
            com.google.firebase.auth.FirebaseAuth.getInstance(staffApp()).signOut()
            auth.signOut()
        }
    }
}

// زر عائم يتحرك ويفتح نافذة صغيرة فوق الصفحة
@Composable
fun Floating(icon: String, title: String, side: Alignment, badge: Int = 0, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var big by remember { mutableStateOf(false) }
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(side).padding(8.dp)
            .absoluteOffset { IntOffset(x.toInt(), y.toInt()) }
            .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); x += drag.x; y += drag.y } }
            .clickable { open = !open }) {
            BadgedBox(badge = { if (badge > 0) Badge { Text("$badge") } }) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF006B4F)), Alignment.Center) {
                    Text(icon, fontSize = 24.sp)
                }
            }
        }
        if (open) Card(Modifier.align(Alignment.BottomCenter).imePadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 90.dp).fillMaxWidth().fillMaxHeight(if (big) 0.85f else 0.5f),
            shape = RoundedCornerShape(20.dp), elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF006B4F)).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Color.White)
                TextButton({ big = !big }) { Text(if (big) "🗕" else "🗖", color = Color.White) }
                TextButton({ open = false }) { Text("✕", color = Color.White) }
            }
            content()
        }
    }
}
