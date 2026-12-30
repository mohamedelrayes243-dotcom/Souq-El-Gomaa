package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

@Composable
fun CouponsAdmin(store: FirebaseFirestore) {
    val c = LocalContext.current
    val coupons = liveDocs("adminCoupons") { store.collection("coupons") }
    var code by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf(true) }
    var value by remember { mutableStateOf("") }
    var min by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("7") }
    var uses by remember { mutableStateOf("") }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(code, "الكود (مثلاً GOMAA10)") { code = it.uppercase() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(percent, { percent = true }, { Text("نسبة %") })
            FilterChip(!percent, { percent = false }, { Text("مبلغ ثابت") })
        }
        Field(value, if (percent) "نسبة الخصم" else "مبلغ الخصم بالجنيه") { value = it }
        Field(min, "أقل قيمة طلب (اختياري)") { min = it }
        Field(days, "مدة الكوبون بالأيام") { days = it }
        Field(uses, "أقصى عدد استخدام (فاضي = مفتوح)") { uses = it }
        Big("➕ إضافة الكوبون") {
            val id = code.trim()
            val v = value.toDoubleOrNull()
            val d = days.toIntOrNull()
            if (id.length < 3 || id.contains("/") || v == null || v <= 0 || (percent && v > 100) || d == null || d !in 1..3650)
                c.toast("راجع الكود والخصم والمدة")
            else if (coupons.any { it.text("code") == id }) c.toast("الكود موجود قبل كده")
            else {
                val now = System.currentTimeMillis()
                store.collection("coupons").document(id).set(mapOf("code" to id, "type" to if (percent) "percent" else "fixed",
                    "value" to v, "minOrder" to (min.toDoubleOrNull() ?: 0.0), "maxUses" to (uses.toIntOrNull() ?: 0), "usedCount" to 0,
                    "active" to true, "startAt" to Timestamp(Date(now)), "endAt" to Timestamp(Date(now + d * 86_400_000L))))
                    .addOnSuccessListener { code = ""; value = ""; c.toast("اتضاف") }.addOnFailureListener(::fail)
            }
        }
        coupons.forEach { k ->
            val end = k.getTimestamp("endAt")?.toDate()
            val state = if (end != null && end.before(Date())) "منتهي" else if (k.getBoolean("active") == true) "شغال" else "موقوف"
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text("${k.text("code")} — ${k.text("value")}${if (k.text("type") == "fixed") " ج.م" else "%"} — $state")
                    Text("لحد: ${end?.let { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm").format(it) } ?: "مفتوح"} | استُخدم ${k.text("usedCount")}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(k.getBoolean("active") == true, { k.reference.update("active", it).addOnFailureListener(::fail) })
                        ConfirmButton("🗑️ مسح", "تمسح ${k.text("code")}؟") { k.reference.delete().addOnFailureListener(::fail) }
                    }
                }
            }
        }
    }
}
