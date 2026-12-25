package com.souqelgomaa.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

// تقييم العميل بعد التسليم، وبيوصل للمدير
@Composable
fun RateOrder(o: DocumentSnapshot) {
    val c = LocalContext.current
    val saved = o.num("customerRating").toInt()
    var editing by remember(o.id) { mutableStateOf(false) }
    var stars by remember(o.id, saved) { mutableStateOf(saved) }
    var comment by remember(o.id) { mutableStateOf(o.text("customerComment")) }
    var busy by remember(o.id) { mutableStateOf(false) }
    val open = saved == 0 || editing
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (open) "قيّم الطلب: " else "تقييمك: ")
            (1..5).forEach { s ->
                Text(if (s <= stars) "★" else "☆", color = Gold, fontSize = 30.sp,
                    modifier = Modifier.clickable(enabled = open) { stars = s }.padding(3.dp))
            }
        }
        if (open) {
            Field(comment, "رأيك (اختياري)") { comment = it.take(300) }
            Button({
                if (stars == 0) c.toast("اختار عدد النجوم الأول")
                else {
                    busy = true
                    o.reference.update(mapOf("customerRating" to stars, "customerComment" to comment.trim(),
                        "ratedAt" to FieldValue.serverTimestamp()))
                        .addOnSuccessListener {
                            busy = false; editing = false
                            notifyUser(ADMIN_ID, "⭐ تقييم جديد: $stars من 5",
                                "الأوردر ${o.text("code")} — ${o.text("name")} ${o.text("phone")}\n${comment.trim()}")
                            c.toast("وصل تقييمك للمدير، شكرًا ❤️")
                        }
                        .addOnFailureListener { busy = false; c.toast("تعذر إرسال التقييم: ${it.message}") }
                }
            }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !busy) {
                Text(if (busy) "جاري الإرسال..." else "إرسال التقييم")
            }
        } else {
            if (o.text("customerComment").isNotEmpty()) Text(o.text("customerComment"), fontSize = 13.sp)
            TextButton({ editing = true }) { Text("تعديل التقييم") }
        }
    }
}

@Composable
fun AdminRatings(orders: List<DocumentSnapshot>) {
    val c = LocalContext.current
    val rated = orders.filter { it.num("customerRating") > 0 }
        .sortedByDescending { it.getTimestamp("ratedAt")?.seconds ?: 0L }
    val average = if (rated.isEmpty()) 0.0 else rated.sumOf { it.num("customerRating") } / rated.size
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("⭐ تقييمات العملاء (${rated.size}) — المتوسط ${"%.1f".format(average)}", fontSize = 20.sp)
        if (rated.isEmpty()) Text("مفيش تقييمات لسه")
        else Big("📤 مشاركة التقييمات PDF") {
            sharePdf(c, "تقييمات العملاء", listOf("المتوسط: ${"%.1f".format(average)} من 5"), listOf(PdfSection("التقييمات",
                listOf("الأوردر", "العميل", "الموبايل", "المندوب", "التقييم", "الرأي"),
                rated.map { listOf(it.text("code"), it.text("name"), it.text("phone"), it.text("courierName"),
                    "${it.num("customerRating").toInt()} / 5", it.text("customerComment")) })))
        }
        rated.forEach { o ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Stars(o.num("customerRating").toInt())
                    Text("${o.text("code")} — ${o.text("name")} | ${o.text("phone")}")
                    if (o.text("courierName").isNotEmpty()) Text("🛵 ${o.text("courierName")}")
                    if (o.text("customerComment").isNotEmpty()) Text("💬 ${o.text("customerComment")}")
                }
            }
        }
    }
}