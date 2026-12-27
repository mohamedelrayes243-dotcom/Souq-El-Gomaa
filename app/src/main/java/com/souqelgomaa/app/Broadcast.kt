package com.souqelgomaa.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.*
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.QuerySnapshot

fun local(c: Context) = c.applicationContext.getSharedPreferences("alerts", Context.MODE_PRIVATE)
fun sentAt(d: DocumentSnapshot) = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L

// رسايل "للجميع": آخر مرة اتفتحت، واللي المستخدم مسحه من موبايله
object Seen {
    val at = mutableStateMapOf<String, Long>()
    var hidden by mutableStateOf(setOf<String>())
    fun load(c: Context) {
        listOf("notifications", "messages").forEach { at[it] = local(c).getLong("seen_$it", 0L) }
        hidden = local(c).getStringSet("hidden", emptySet()).orEmpty().toSet()
    }
    fun mark(c: Context, kind: String, time: Long) {
        if (time > (at[kind] ?: 0L)) { at[kind] = time; local(c).edit().putLong("seen_$kind", time).apply() }
    }
    fun unhide(c: Context, id: String) {
        hidden = hidden - id
        local(c).edit().putStringSet("hidden", hidden).apply()
    }
    fun hide(c: Context, id: String) {
        hidden = hidden + id
        local(c).edit().putStringSet("hidden", hidden).apply()
    }
}

@Composable
fun broadcasts(kind: String): List<DocumentSnapshot> {
    var list by remember(kind) { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(kind) {
        val l = db.collection("broadcasts").whereEqualTo("kind", kind)
            .addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    return list.filter { it.id !in Seen.hidden }
}

// فحص كل ربع ساعة تقريبًا حتى لو التطبيق مقفول
class AlertJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        initFirebase(this)
        Prefs.start(this)
        val now = System.currentTimeMillis()
        val since = local(this).getLong("since", now)
        val uid = auth.currentUser?.uid
        val tasks = mutableListOf(db.collection("broadcasts").get())
        if (uid != null) listOf("notifications", "messages").forEach {
            tasks.add(db.collection(it).whereEqualTo("userId", uid).get())
        }
        if (uid != null) tasks.add((if (uid == ADMIN_ID) db.collection("chats").whereEqualTo("from", "customer")
            else db.collection("chats").whereEqualTo("userId", uid)).get())
        Tasks.whenAllComplete(tasks).addOnCompleteListener {
            tasks.filter { it.isSuccessful }.flatMap { (it.result as QuerySnapshot).documents }
                .filter { sentAt(it) > since && it.getBoolean("read") != true }
                .forEach { d ->
                    if (d.reference.parent.id == "chats") {
                        if (!Prefs.muteMessages && (uid == ADMIN_ID || d.text("from") == "admin"))
                            ring(this, d.id, "💬 رسالة جديدة", d.text("text"), "chat")
                    } else {
                        val message = d.reference.parent.id == "messages" || d.text("kind") == "messages"
                        if (!(if (message) Prefs.muteMessages else Prefs.muteAlerts)) ring(this, d.id, d.text("title"), d.text("body"), if (message) "messages" else "notifications")
                    }
                }
            if (tasks.all { it.isSuccessful }) local(this).edit().putLong("since", now).apply()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}

fun scheduleAlerts(c: Context) {
    Seen.load(c)
    if (!local(c).contains("since")) local(c).edit().putLong("since", System.currentTimeMillis()).apply()
    val scheduler = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
    if (scheduler.allPendingJobs.none { it.id == 7 }) scheduler.schedule(
        JobInfo.Builder(7, ComponentName(c, AlertJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15 * 60 * 1000L).setPersisted(true).build())
}