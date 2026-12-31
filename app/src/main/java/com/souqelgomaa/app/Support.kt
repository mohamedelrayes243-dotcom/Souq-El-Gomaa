package com.souqelgomaa.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

var supportOpen by mutableStateOf(false)
var supportPanelRequest by mutableStateOf(false)

private const val PART = 700_000
private const val MAX_FILE = 3 * 1024 * 1024

private fun threadRef(id: String) = db.collection("support_chats").document(id)

private fun clock(d: DocumentSnapshot, field: String) = d.getTimestamp(field)?.toDate()?.let {
    java.text.SimpleDateFormat("MM/dd | hh:mm a", java.util.Locale("ar", "EG")).format(it)
} ?: "⏳"

// الرسالة والملف (مقسم أجزاء) بيتحفظوا مرة واحدة
private fun sendSupport(c: Context, customerId: String, customerName: String, fromSupport: Boolean, type: String,
                        text: String, bytes: ByteArray?, fileName: String, done: (Boolean) -> Unit) {
    val uid = auth.currentUser?.uid ?: return done(false)
    val thread = threadRef(customerId)
    val message = thread.collection("messages").document()
    val parts = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP).chunked(PART) }.orEmpty()
    val from = if (fromSupport) "support" else "customer"
    val preview = when (type) { "image" -> "📷 صورة"; "audio" -> "🎤 تسجيل صوتي"; "file" -> "📎 $fileName"; else -> text }
    val batch = db.batch()
    batch.set(message, mapOf("from" to from, "senderId" to uid, "type" to type, "text" to text,
        "fileName" to fileName, "parts" to parts.size, "createdAt" to FieldValue.serverTimestamp()))
    parts.forEachIndexed { i, p -> batch.set(message.collection("parts").document("$i"), mapOf("data" to p)) }
    val head = mutableMapOf<String, Any>("customerId" to customerId, "last" to preview.take(100), "lastFrom" to from,
        "updatedAt" to FieldValue.serverTimestamp(),
        (if (fromSupport) "unreadCustomer" else "unreadSupport") to FieldValue.increment(1))
    if (!fromSupport) head["customerName"] = customerName
    batch.set(thread, head, SetOptions.merge())
    batch.commit().addOnSuccessListener {
        if (fromSupport) notifyUser(customerId, "🎧 رد من خدمة العملاء", preview)
        done(true)
    }.addOnFailureListener { c.toast("تعذر الإرسال: ${it.message}"); done(false) }
}

// ينزل الملف مرة ويحفظه على الموبايل
private fun fetch(c: Context, customerId: String, m: DocumentSnapshot, done: (File) -> Unit) {
    val safe = m.text("fileName").replace(Regex("[\\\\/]"), "_").ifEmpty { "file" }
    val dir = File(c.cacheDir, "support/${m.id}").apply { mkdirs() }
    val file = File(dir, safe)
    if (file.exists() && file.length() > 0) return done(file)
    threadRef(customerId).collection("messages").document(m.id).collection("parts").get()
        .addOnSuccessListener { s ->
            runCatching {
                val data = s.documents.sortedBy { it.id.toInt() }.joinToString("") { it.text("data") }
                check(s.size() == m.num("parts").toInt()) { "الملف ناقص" }
                file.writeBytes(Base64.decode(data, Base64.NO_WRAP))
            }.onSuccess { done(file) }.onFailure { c.toast("تعذر تحميل الملف") }
        }
        .addOnFailureListener { c.toast("تعذر تحميل الملف: ${it.message}") }
}

private fun openFile(c: Context, f: File) {
    runCatching {
        val type = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(fileUri(c, f), type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.onFailure { c.toast("مفيش تطبيق يفتح الملف ده") }
}

@Composable
private fun AudioMessage(customerId: String, m: DocumentSnapshot, color: Color) {
    val c = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stop() { player?.release(); player = null }
    DisposableEffect(m.id) { onDispose { stop() } }
    TextButton({
        if (player != null) stop()
        else fetch(c, customerId, m) { f ->
            runCatching {
                player = MediaPlayer().apply {
                    setDataSource(f.absolutePath); prepare()
                    setOnCompletionListener { stop() }
                    start()
                }
            }.onFailure { c.toast("تعذر تشغيل التسجيل") }
        }
    }) { Text(if (player != null) "⏹️ إيقاف" else "▶️ تسجيل صوتي ${m.text("text")}", color = color) }
}

@Composable
private fun Bubble(customerId: String, m: DocumentSnapshot, mine: Boolean) {
    val c = LocalContext.current
    val back = if (mine) Green else MaterialTheme.colorScheme.secondaryContainer
    val front = if (mine) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
    var ask by remember(m.id) { mutableStateOf(false) }
    if (ask) androidx.compose.material3.AlertDialog(onDismissRequest = { ask = false }, title = { Text("تمسح الرسالة؟") },
        confirmButton = { TextButton({ ask = false; m.reference.delete().addOnFailureListener { c.toast("تعذر المسح") } }) { Text("مسح") } },
        dismissButton = { TextButton({ ask = false }) { Text("إلغاء") } })
    Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterStart else Alignment.CenterEnd) {
        Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(18.dp)).background(back)
            .padding(horizontal = 12.dp, vertical = 8.dp)) {
            when (m.text("type")) {
                "image" -> {
                    var file by remember(m.id) { mutableStateOf<File?>(null) }
                    var full by remember(m.id) { mutableStateOf(false) }
                    LaunchedEffect(m.id) { fetch(c, customerId, m) { file = it } }
                    val f = file
                    if (f == null) Text("📷 جاري التحميل...", color = front)
                    else AsyncImage(f, "صورة", Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)).clickable { full = true },
                        contentScale = ContentScale.Crop)
                    if (full && f != null) Dialog(onDismissRequest = { full = false }) {
                        AsyncImage(f, "صورة", Modifier.fillMaxWidth().clickable { full = false })
                    }
                }
                "audio" -> AudioMessage(customerId, m, front)
                "file" -> TextButton({ fetch(c, customerId, m) { openFile(c, it) } }) {
                    Text("📎 ${m.text("fileName")}", color = front)
                }
                else -> Text(m.text("text"), color = front)
            }
            Text(clock(m, "createdAt"), fontSize = 10.sp, color = front.copy(alpha = 0.7f))
        }
            if (mine) Column(Modifier.padding(6.dp).clickable { ask = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🗑️", Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFD32F2F)).padding(6.dp))
                Text("مسح", color = Color(0xFFD32F2F), fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun SupportThread(customerId: String, customerName: String, fromSupport: Boolean, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember(customerId) { mutableStateOf(listOf<DocumentSnapshot>()) }
    var text by remember(customerId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var seconds by remember { mutableStateOf(0) }
    val record = remember { File(c.cacheDir, "record.m4a") }
    val unreadField = if (fromSupport) "unreadSupport" else "unreadCustomer"

    DisposableEffect(customerId) {
        val a = threadRef(customerId).collection("messages").orderBy("createdAt", Query.Direction.ASCENDING).limitToLast(100)
            .addSnapshotListener { s, e ->
                if (s != null) list = s.documents
                if (e != null) c.toast("تعذر تحميل المحادثة: ${e.code}")
            }
        // فتح المحادثة يصفر العداد
        val b = threadRef(customerId).addSnapshotListener { s, _ ->
            if (s != null && s.exists() && s.num(unreadField) > 0) s.reference.update(unreadField, 0)
        }
        onDispose { a.remove(); b.remove(); recorder?.release(); recorder = null }
    }
    val state = rememberLazyListState()
    LaunchedEffect(list.size) { if (list.isNotEmpty()) state.scrollToItem(list.lastIndex) }

    fun send(type: String, body: String, bytes: ByteArray?, name: String, failed: () -> Unit = {}) {
        busy = bytes != null
        sendSupport(c, customerId, customerName, fromSupport, type, body, bytes, name) { ok -> busy = false; if (!ok) failed() }
    }

    fun finish(sendIt: Boolean) {
        val r = recorder ?: return
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        if (sendIt && ok && record.length() in 1..MAX_FILE.toLong())
            send("audio", "(%d:%02d)".format(seconds / 60, seconds % 60), record.readBytes(), "voice.m4a")
        else if (sendIt) c.toast("التسجيل قصير أوي")
    }

    fun start() {
        runCatching {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(32000)
            r.setAudioSamplingRate(22050)
            r.setOutputFile(record.absolutePath)
            r.prepare()
            r.start()
            seconds = 0
            recorder = r
        }.onFailure { c.toast("تعذر بدء التسجيل") }
    }

    // أقصى تسجيل دقيقتين
    LaunchedEffect(recorder) {
        while (recorder != null) {
            kotlinx.coroutines.delay(1000)
            seconds++
            if (seconds >= 120) finish(true)
        }
    }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else c.toast("لازم تسمح بالمايك عشان تسجل")
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching { Base64.decode(imageData(c, uri).substringAfter(","), Base64.DEFAULT) }
            .onSuccess { send("image", "", it, "photo.jpg") }.onFailure { c.toast("تعذر قراءة الصورة") }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    var name = "file"
                    c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) name = it.getString(0) ?: name
                    }
                    val out = java.io.ByteArrayOutputStream()
                    c.contentResolver.openInputStream(uri)!!.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            check(out.size() <= MAX_FILE) { "big" }
                        }
                    }
                    name to out.toByteArray()
                }
            }
            result.onSuccess { send("file", "", it.second, it.first) }
                .onFailure { c.toast(if (it.message == "big") "أقصى حجم للملف 3 ميجا" else "تعذر قراءة الملف") }
        }
    }

    val prefs = c.getSharedPreferences("support_hidden", 0)
    var hidden by remember(customerId) { mutableStateOf(prefs.getStringSet(customerId, emptySet()).orEmpty()) }
    var clear by remember { mutableStateOf(false) }
    if (clear) androidx.compose.material3.AlertDialog(onDismissRequest = { clear = false }, title = { Text("تمسح المحادثة كلها؟") },
        confirmButton = { TextButton({
            clear = false
            // بتختفي من الجهاز فوراً، وبتتمسح من السيرفر لو الصلاحيات تسمح
            hidden = hidden + list.map { it.id }
            prefs.edit().putStringSet(customerId, hidden).apply()
            list.forEach { it.reference.delete() }
        }) { Text("مسح") } },
        dismissButton = { TextButton({ clear = false }) { Text("إلغاء") } })
    Column(modifier.fillMaxWidth()) {
        if (list.any { it.id !in hidden }) TextButton({ clear = true }) { Text("🗑️ مسح المحادثة") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (list.isEmpty()) item { Text(if (fromSupport) "مفيش رسائل لسه" else "أهلاً بيك 👋 اكتب رسالتك أو ابعت صورة أو تسجيل") }
            items(list.filter { it.id !in hidden }, key = { it.id }) { m ->
                Row(verticalAlignment = Alignment.Bottom) {
                    if (!fromSupport && m.text("from") == "support") RoundIcon("headset", 30.dp)
                    Box(Modifier.weight(1f)) { Bubble(customerId, m, (m.text("from") == "support") == fromSupport) }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (recorder != null) Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔴 جاري التسجيل %d:%02d".format(seconds / 60, seconds % 60), Modifier.weight(1f))
            TextButton({ finish(false) }) { Text("إلغاء") }
            Button({ finish(true) }) { Text("إرسال") }
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon("camera", 38.dp) { pickImage.launch("image/*") }
            RoundIcon("clip", 38.dp) { pickFile.launch("*/*") }
            OutlinedTextField(text, { text = it.take(2000) }, Modifier.weight(1f), maxLines = 4, shape = RoundedCornerShape(22.dp),
                placeholder = { Text("رسالتك") })
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(46.dp).clip(CircleShape).background(Green).clickable {
                val t = text.trim()
                if (t.isNotEmpty()) { text = ""; send("text", t, null, "") { text = t } }
                else if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                else mic.launch(Manifest.permission.RECORD_AUDIO)
            }, Alignment.Center) { Text(if (text.isBlank()) "🎤" else "➤", color = Color.White, fontSize = 20.sp) }
        }
    }
}

// أيقونة خدمة العملاء العائمة عند العميل
@Composable
fun BoxScope.SupportBubble() {
    if (!Config.shows("support")) return
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    var unread by remember { mutableStateOf(0) }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    DisposableEffect(uid) {
        unread = 0
        val l = uid?.let { id -> threadRef(id).addSnapshotListener { s, _ -> unread = s?.num("unreadCustomer")?.toInt() ?: 0 } }
        onDispose { l?.remove() }
    }
    Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(start = 10.dp, end = 10.dp, bottom = 90.dp)
        .absoluteOffset { IntOffset(x.toInt(), y.toInt()) }
        .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); x += drag.x; y += drag.y } }
        .clickable { supportOpen = true }) {
        BadgedBox(badge = { if (unread > 0) Badge { Text("$unread") } }) {
            RoundIcon("headset", 46.dp)
        }
    }
    if (supportOpen) SupportWindow { supportOpen = false }
}

@Composable
private fun SupportWindow(close: () -> Unit) {
    val c = LocalContext.current
    val user = auth.currentUser
    FloatPage(close) { max ->
        PopupHeader("خدمة العملاء", close)
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.souq_logo), null,
            Modifier.fillMaxWidth().height(44.dp).padding(top = 6.dp))
        if (user == null) Text("سجّل دخول من «حسابي» عشان تبدأ الشات", Modifier.padding(20.dp))
        else SupportThread(user.uid, user.displayName.orEmpty().ifBlank { user.email?.substringBefore("@") ?: "عميل" },
            false, Modifier.height(max * 0.75f))
    }
}

// صفحة موظف خدمة العملاء (والمدير): كل المحادثات
@Composable
fun SupportDesk() {
    val c = LocalContext.current
    var threads by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var open by remember { mutableStateOf<String?>(null) }
    var q by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val l = db.collection("support_chats").orderBy("updatedAt", Query.Direction.DESCENDING).limit(200)
            .addSnapshotListener { s, e ->
                if (s != null) threads = s.documents
                if (e != null) c.toast("تعذر تحميل المحادثات: ${e.code}")
            }
        onDispose { l.remove() }
    }
    val current = threads.find { it.id == open }
    if (current != null) {
        BackHandler { open = null }
        val name = current.text("customerName").ifEmpty { "عميل" }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(Green), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ open = null }) { Text("← رجوع", color = Color.White) }
                Text(name, color = Color.White, fontSize = 17.sp)
            }
            SupportThread(current.id, name, true, Modifier.weight(1f))
        }
    } else Column(Modifier.fillMaxSize()) {
        Text("🎧 محادثات العملاء", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 20.sp)
        SouqSearch(q, "ابحث باسم العميل") { q = it }
        LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = threads.filter { matches(q, it.text("customerName"), it.text("last")) }
            if (shown.isEmpty()) item { Text("مفيش محادثات") }
            items(shown, key = { it.id }) { t ->
                val unread = t.num("unreadSupport").toInt()
                val name = t.text("customerName").ifEmpty { "عميل" }
                Card(Modifier.fillMaxWidth().clickable { open = t.id }, shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Green), Alignment.Center) {
                            Text(name.take(1), color = Color.White, fontSize = 20.sp)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(name, fontSize = 16.sp)
                            Text(t.text("last"), fontSize = 13.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(clock(t, "updatedAt"), fontSize = 10.sp, color = Color.Gray)
                            if (unread > 0) Badge(containerColor = Color(0xFFD32F2F), contentColor = Color.White) { Text("$unread") }
                        }
                    }
                }
            }
        }
    }
}

// عند المدير: المحادثات وإنشاء حسابات خدمة العملاء
@Composable
fun SupportAdmin() {
    val c = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(tab == 0, { tab = 0 }, { Text("💬 المحادثات") })
            FilterChip(tab == 1, { tab = 1 }, { Text("👥 حسابات خدمة العملاء") })
        }
        if (tab == 0) Box(Modifier.weight(1f)) { SupportDesk() }
        else {
            val agents = liveDocs("agents") { db.collection("support_agents") }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("إضافة حساب جديد من قسم «➕ إنشاء حسابات العاملين»") }
                items(agents, key = { it.id }) { a ->
                    val on = a.text("status") == "approved"
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("🎧 ${a.text("name")} — ${a.text("phone")}")
                            Row {
                                TextButton({ a.reference.update("status", if (on) "rejected" else "approved") }) { Text(if (on) "إيقاف" else "تفعيل") }
                                ConfirmButton("🗑️ مسح", "تمسح حساب ${a.text("name")}؟") { a.reference.delete() }
                            }
                        }
                    }
                }
            }
        }
    }
}
// أيقونات بشكل المتجر: رسم أخضر غامق جوه دايرة رصاصي
@Composable
fun RoundIcon(kind: String, size: androidx.compose.ui.unit.Dp, onClick: (() -> Unit)? = null) {
    val base = Modifier.padding(2.dp).size(size).clip(CircleShape).background(Color(0xFFE9EBEC))
    Box(if (onClick != null) base.clickable { Haptic.tap(); onClick() } else base, Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(size * 0.55f)) {
            val u = this.size.width / 24f
            val ink = Green
            val line = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u)
            fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
            fun box(w: Float, h: Float) = androidx.compose.ui.geometry.Size(w * u, h * u)
            val round = androidx.compose.ui.geometry.CornerRadius(3 * u)
            when (kind) {
                "camera" -> {
                    drawRoundRect(ink, at(2f, 6f), box(20f, 14f), round, style = line)
                    drawCircle(ink, 3.8f * u, at(12f, 13f), style = line)
                    drawLine(ink, at(8f, 4f), at(16f, 4f), 2.2f * u)
                }
                "clip" -> {
                    drawRoundRect(ink, at(7f, 2f), box(10f, 20f), androidx.compose.ui.geometry.CornerRadius(5 * u), style = line)
                    drawLine(ink, at(12f, 7f), at(12f, 17f), 2.2f * u)
                }
                else -> {
                    drawArc(ink, 180f, 180f, false, at(4f, 3f), box(16f, 18f), style = line)
                    drawRoundRect(ink, at(2.5f, 12f), box(5f, 8f), round)
                    drawRoundRect(ink, at(16.5f, 12f), box(5f, 8f), round)
                }
            }
        }
    }
}
