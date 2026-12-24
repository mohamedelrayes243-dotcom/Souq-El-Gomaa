package com.souqelgomaa.app

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

// تاريخ ووقت الأوردر
fun orderDate(o: DocumentSnapshot): String = o.getTimestamp("createdAt")?.toDate()?.let {
    java.text.SimpleDateFormat("yyyy/MM/dd - hh:mm a", java.util.Locale("ar", "EG")).format(it)
} ?: o.text("date")

@Composable
fun BestSellers(orders: List<DocumentSnapshot>) {
    val c = LocalContext.current
    val doc = db.collection("settings").document("stats")
    var stats by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(Unit) {
        val l = doc.addSnapshotListener { s, _ -> stats = s }
        onDispose { l.remove() }
    }
    val from = stats?.getTimestamp("resetAt")?.toDate()
    val hidden = stats?.getBoolean("hidden") == true
    fun save(values: Map<String, Any>) {
        doc.set(values, SetOptions.merge()).addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    val sold = mutableMapOf<String, Int>()
    orders.filter { it.text("status") !in listOf("cancelled", "returned") }
        .filter { from == null || it.getTimestamp("createdAt")?.toDate()?.after(from) == true }
        .forEach { o ->
            (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                val name = it["name"].toString()
                sold[name] = (sold[name] ?: 0) + (it["qty"]?.toString()?.toIntOrNull() ?: 1)
            }
        }
    val all = sold.entries.sortedByDescending { it.value }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🏆 الأكثر مبيعًا", fontSize = 20.sp)
        Row {
            TextButton({
                if (all.isEmpty()) c.toast("مفيش بيانات تتحفظ")
                else {
                    val report = "الأكثر مبيعًا - سوق الجمعة\n" + all.joinToString("\n") { "${it.key} × ${it.value}" }
                    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, report), "حفظ التقرير"))
                }
            }) { Text("💾 حفظ") }
            TextButton({ save(mapOf("hidden" to !hidden)) }) { Text(if (hidden) "👁️ إظهار" else "🙈 إخفاء") }
            ConfirmButton("🗑️ مسح", "تبدأ العد من الصفر؟ الأوردرات نفسها مش هتتمسح.") {
                save(mapOf("resetAt" to FieldValue.serverTimestamp()))
            }
        }
        if (from != null) TextButton({ save(mapOf("resetAt" to FieldValue.delete())) }) { Text("↩️ استرجاع كل البيانات") }
        if (hidden) Text("البيانات مخفية")
        else if (all.isEmpty()) Text("مفيش مبيعات لسه")
        else all.take(10).forEach { Card(Modifier.fillMaxWidth()) { Text("${it.key} × ${it.value}", Modifier.padding(10.dp)) } }
    }
}