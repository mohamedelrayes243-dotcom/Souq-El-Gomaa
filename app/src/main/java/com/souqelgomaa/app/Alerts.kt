package com.souqelgomaa.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.os.IBinder
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange

fun ring(c: Context, id: String, title: String, body: String, target: String = "notifications") {
    // نفس التنبيه ميتكررش
    val rung = local(c).getStringSet("rung", emptySet()).orEmpty()
    if (id in rung) return
    local(c).edit().putStringSet("rung", (rung.toList().takeLast(300) + id).toSet()).apply()
    val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (manager.areNotificationsEnabled()) {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("orders", "الأوردرات", NotificationManager.IMPORTANCE_HIGH))
            android.app.Notification.Builder(c, "orders")
        } else @Suppress("DEPRECATION") android.app.Notification.Builder(c)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        val open = PendingIntent.getActivity(c, id.hashCode(), Intent(c, MainActivity::class.java)
            .putExtra("open", target).putExtra("note", id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(id.hashCode(), builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
            .setContentText(body).setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).setVisibility(android.app.Notification.VISIBILITY_PUBLIC).build())
    } else {
        RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        c.toast(title)
    }
}

fun initFirebase(c: Context) {
    if (FirebaseApp.getApps(c).isEmpty()) FirebaseApp.initializeApp(c, FirebaseOptions.Builder()
        .setApiKey("AIzaSyA0unzu0q_DXKIdeek-Wy-Ua_hFDRbzbwg")
        .setApplicationId("1:541725943499:android:f80138205e4a8337791d4e")
        .setProjectId("sharkia-shopping").build())
}

// بيسمع للإشعارات والرسائل والمحادثات
fun watchAlerts(c: Context, uid: String?): List<ListenerRegistration> {
    // أي حاجة وصلت بعد آخر فحص تطلع، حتى لو التطبيق كان مقفول
    fun since() = local(c).getLong("since", System.currentTimeMillis()) - 120_000
    fun watch(query: Query, title: String, target: String, wanted: (DocumentSnapshot) -> Boolean) =
        query.addSnapshotListener { s, _ ->
            s?.documentChanges?.filter { it.type != DocumentChange.Type.REMOVED }?.map { it.document }
                ?.filter { sentAt(it) > since() && wanted(it) }?.sortedBy { sentAt(it) }?.forEach { d ->
                    val message = title != ""
                    if (!(if (message) Prefs.muteMessages else Prefs.muteAlerts))
                        ring(c, d.id, if (message) title else d.text("title"),
                            d.text(if (d.contains("text")) "text" else "body"), target)
                }
        }
    // رسائل العملاء لخدمة العملاء
    fun support() = db.collection("support_chats").whereEqualTo("lastFrom", "customer").addSnapshotListener { s, _ ->
        s?.documents?.forEach {
            val at = it.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
            if (at > since() && it.num("unreadSupport") > 0 && !Prefs.muteMessages)
                ring(c, "sup_${it.id}_$at", "🎧 ${it.text("customerName")}", it.text("last"), "support_panel")
        }
    }
    val unread = { d: DocumentSnapshot -> d.getBoolean("read") != true }
    // رسائل الجميع بتوصل حتى للزائر
    val everyone = db.collection("broadcasts").addSnapshotListener { s, _ ->
        s?.documents?.filter { sentAt(it) > since() }?.forEach {
            val message = it.text("kind") == "messages"
            if (!(if (message) Prefs.muteMessages else Prefs.muteAlerts)) ring(c, it.id, it.text("title"), it.text("body"), if (message) "messages" else "notifications")
        }
    }
    if (uid == null) return listOf(everyone)
    val chats = if (uid == ADMIN_ID) db.collection("chats").whereEqualTo("from", "customer")
                else db.collection("chats").whereEqualTo("userId", uid)
    var desk: ListenerRegistration? = if (uid == ADMIN_ID) support() else null
    val agent = if (uid == ADMIN_ID) null else
        db.collection("support_agents").document(uid).addSnapshotListener { s, _ ->
            val on = s?.getString("status") == "approved"
            if (on && desk == null) desk = support()
            if (!on) { desk?.remove(); desk = null }
        }
    return listOf(everyone,
        watch(db.collection("notifications").whereEqualTo("userId", uid), "", "notifications", unread),
        watch(db.collection("messages").whereEqualTo("userId", uid), "✉️ رسالة جديدة", "messages", unread),
        watch(chats, "💬 رسالة جديدة", "chat") { uid == ADMIN_ID || it.text("from") == "admin" },
        ListenerRegistration { agent?.remove(); desk?.remove() })
}

// خدمة بتفضل شغالة بره التطبيق لأي حد مسجل دخول
class AlertService : Service() {
    private var listeners = listOf<ListenerRegistration>()
    private var watching: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        initFirebase(this)
        Prefs.start(this)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("service", "استقبال الإشعارات", NotificationManager.IMPORTANCE_LOW))
            android.app.Notification.Builder(this, "service")
        } else @Suppress("DEPRECATION") android.app.Notification.Builder(this)
        startForeground(1, builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("سوق الجمعة")
            .setContentText("الإشعارات شغالة").setOngoing(true).build())
        val uid = auth.currentUser?.uid
        if (uid == null) { stopSelf(); return START_NOT_STICKY }
        if (uid != watching) {
            listeners.forEach { it.remove() }
            listeners = watchAlerts(this, uid)
            watching = uid
        }
        return START_STICKY
    }

    override fun onDestroy() {
        listeners.forEach { it.remove() }
        super.onDestroy()
    }
}

@Composable
fun SoundAlerts() {
    val c = LocalContext.current
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val signedIn = uid != null
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(uid) {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(uid) {
        val service = Intent(c, AlertService::class.java)
        if (signedIn) runCatching { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(service) else c.startService(service) }
        else { kotlinx.coroutines.delay(4000); c.stopService(service) }
    }
    DisposableEffect(uid) {
        val l = if (signedIn) emptyList() else watchAlerts(c, null)
        onDispose { l.forEach { it.remove() } }
    }
}

// العداد الأحمر على أيقونة المندوب أو التاجر أو المدير
@Composable
fun panelCount(route: String): Int {
    if (route == "admin_panel") return adminPending()
    if (route == "support") {
        var waiting by remember { mutableStateOf(0) }
        DisposableEffect(Unit) {
            val l = db.collection("support_chats").whereGreaterThan("unreadSupport", 0)
                .addSnapshotListener { s, _ -> if (s != null) waiting = s.size() }
            onDispose { l.remove() }
        }
        return waiting
    }
    if (route != "courier" && route != "merchant") return 0
    val uid = auth.currentUser?.uid ?: return 0
    var count by remember(route, uid) { mutableStateOf(0) }
    DisposableEffect(route, uid) {
        val orders = db.collection("orders")
        val query = if (route == "courier") orders.whereEqualTo("courierId", uid)
                    else orders.whereArrayContains("merchantIds", uid)
        val l = query.addSnapshotListener { s, _ ->
            if (s != null) count = s.documents.count {
                val status = it.text("status")
                if (route == "courier") status in listOf("pending", "confirmed", "preparing", "ready")
                else status in listOf("pending", "confirmed", "preparing") &&
                    uid !in (it.get("readyBy") as? List<*>).orEmpty()
            }
        }
        onDispose { l.remove() }
    }
    return count
}