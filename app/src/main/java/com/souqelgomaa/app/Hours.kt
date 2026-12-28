package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Calendar
import java.util.TimeZone

// مواعيد العمل: hours/{رقم المكان أو التاجر}
object Shops {
    private var hours by mutableStateOf(mapOf<String, DocumentSnapshot>())
    private var places by mutableStateOf(mapOf<String, DocumentSnapshot>())
    private var now by mutableStateOf(minutesNow())
    private var started = false

    private fun minutesNow() = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))
        .let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

    fun start() {
        if (started) return
        started = true
        db.collection("hours").addSnapshotListener { s, _ -> if (s != null) hours = s.documents.associateBy { it.id } }
        db.collection("restaurants").addSnapshotListener { s, _ -> if (s != null) places = s.documents.associateBy { it.id } }
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        h.post(object : Runnable { override fun run() { now = minutesNow(); h.postDelayed(this, 30000) } })
    }

    fun minutes(t: String): Int? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(t.trim()) ?: return null
        val (a, b) = m.destructured
        return if (a.toInt() < 24 && b.toInt() < 60) a.toInt() * 60 + b.toInt() else null
    }

    fun openNow(id: String): Boolean? {
        val d = hours[id] ?: return null
        val from = minutes(d.text("openAt")) ?: return null
        val to = minutes(d.text("closeAt")) ?: return null
        return when {
            from == to -> true
            from < to -> now >= from && now < to
            else -> now >= from || now < to // بيقفل بعد نص الليل
        }
    }

    private fun show(m: Int) = "${if (m / 60 % 12 == 0) 12 else m / 60 % 12}" +
        (if (m % 60 == 0) "" else ":%02d".format(m % 60)) + if (m < 720) " ص" else " م"

    fun range(id: String): String? {
        val d = hours[id] ?: return null
        val from = minutes(d.text("openAt")) ?: return null
        val to = minutes(d.text("closeAt")) ?: return null
        return if (from == to) "🕒 24 ساعة" else "🕒 من ${show(from)} ل ${show(to)}"
    }

    private fun key(p: Product) = p.extra["restaurantId"].orEmpty().ifEmpty { p.merchantId }
    fun id(p: Product) = key(p)
    fun name(p: Product) = places[key(p)]?.text("name")?.ifEmpty { null }
        ?: p.extra["merchantName"].orEmpty().ifEmpty { null }
        ?: hours[p.merchantId]?.text("name")?.ifEmpty { null }
        ?: "سوق الجمعة"
    fun status(p: Product): Boolean? = if (places[key(p)]?.getBoolean("open") == false) false else openNow(key(p))
}

@Composable
fun ShopLine(p: Product) {
    Text("🏪 " + Shops.name(p), fontSize = 10.sp, maxLines = 1, color = Color.Gray)
    val open = Shops.status(p)
    Text(if (open == null) " " else if (open) "● مفتوح" else "● مقفول", fontSize = 10.sp, maxLines = 1,
        fontWeight = FontWeight.Bold, color = if (open == false) Color(0xFFD32F2F) else Green)
}

@Composable
fun HoursEditor(id: String, name: String, store: FirebaseFirestore) {
    val c = LocalContext.current
    var from by remember(id) { mutableStateOf("") }
    var to by remember(id) { mutableStateOf("") }
    LaunchedEffect(id) {
        store.collection("hours").document(id).get().addOnSuccessListener { from = it.text("openAt"); to = it.text("closeAt") }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🕒 مواعيد العمل (نظام 24 ساعة، مثلاً 09:00 و 23:30)", fontWeight = FontWeight.Bold)
            Field(from, "بيفتح الساعة") { from = it }
            Field(to, "بيقفل الساعة") { to = it }
            Button({
                if (Shops.minutes(from) == null || Shops.minutes(to) == null) c.toast("اكتب الوقت كده 09:00")
                else store.collection("hours").document(id)
                    .set(mapOf("openAt" to from.trim(), "closeAt" to to.trim(), "name" to name), SetOptions.merge())
                    .addOnSuccessListener { c.toast("اتحفظت المواعيد") }
                    .addOnFailureListener { c.toast("تعذر: ${it.message}") }
            }) { Text("💾 حفظ المواعيد") }
        }
    }
}