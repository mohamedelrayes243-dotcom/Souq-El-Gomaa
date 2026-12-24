package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot

// للمدير: أوردرات عدى عليها نص ساعة من غير قبول
@Composable
fun LateOrders(orders: List<DocumentSnapshot>, couriers: List<DocumentSnapshot>) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60000); now = System.currentTimeMillis() } }
    val late = orders.filter {
        val at = it.getTimestamp("createdAt")?.toDate()?.time ?: now
        "late_${it.id}" !in Seen.hidden && it.text("status") == "pending" && now - at > 30 * 60000
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    if (late.isEmpty()) return
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text("🔴 ${late.size} أوردر متأخر عن القبول أكتر من نص ساعة")
            late.forEach { o ->
                key(o.id) {
                    Text("${o.text("code")} — ${o.text("name")} ${o.text("phone")}")
                    Text("🕒 ${orderDate(o)}")
                    AssignCourier(o, couriers)
                    TextButton({ Seen.hide(context, "late_${o.id}") }) { Text("🗑️ مسح التنبيه") }
                }
            }
        }
    }
}