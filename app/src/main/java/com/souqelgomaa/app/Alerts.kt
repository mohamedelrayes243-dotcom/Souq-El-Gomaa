package com.souqelgomaa.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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

private fun ring(c: Context, id: String, title: String, body: String) {
    val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (manager.areNotificationsEnabled()) {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("orders", "الأوردرات", NotificationManager.IMPORTANCE_HIGH))
            android.app.Notification.Builder(c, "orders")
        } else @Suppress("DEPRECATION") android.app.Notification.Builder(c)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(id.hashCode(), builder.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
            .setContentText(body).setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).build())
    } else {
        RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        c.toast(title)
    }
}

// صوت وإشعار لأي تنبيه جديد طول ما التطبيق شغال
@Composable
fun SoundAlerts() {
    val c = LocalContext.current
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(uid) {
        if (uid != null && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    DisposableEffect(uid) {
        var first = true
        val id = uid
        val l = if (id == null) null else db.collection("notifications").whereEqualTo("userId", id)
            .addSnapshotListener { s, _ ->
                if (s == null) return@addSnapshotListener
                if (!first && !Prefs.muteAlerts) s.documentChanges.filter {
                    it.type == DocumentChange.Type.ADDED && it.document.getBoolean("read") != true
                }.take(3).forEach {
                    ring(c, it.document.id, it.document.text("title"), it.document.text("body"))
                }
                // أول قراءة من السيرفر هي القديم، متعملش صوت ليها
                if (!s.metadata.isFromCache) first = false
            }
        onDispose { l?.remove() }
    }
}

// العداد الأحمر على أيقونة المندوب أو التاجر أو المدير
@Composable
fun panelCount(route: String): Int {
    if (route == "admin_panel") return adminPending()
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