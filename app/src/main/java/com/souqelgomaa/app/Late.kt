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
    val context = androidx.compose.ui.platform.LocalContext.current
    // اللي ظهر قبل كده مايظهرش تاني
    val shownBefore = remember { Seen.hidden }
    var closed by remember { mutableStateOf(setOf<String>()) }
    val late = orders.filter {
        val at = it.getTimestamp("createdAt")?.toDate()?.time ?: now
        "late_${it.id}" !in shownBefore && it.id !in closed && it.getBoolean("cleared") != true &&
            it.getBoolean("archived") != true && it.text("status") == "pending" && now - at > 30 * 60000
    }
    LaunchedEffect(late.joinToString { it.id }) { late.forEach { Seen.hide(context, "late_${it.id}") } }
    if (late.isEmpty()) return
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text("🔴 ${late.size} أوردر متأخر عن القبول أكتر من نص ساعة")
            late.forEach { o ->
                key(o.id) {
                    Text("${o.text("code")} — ${o.text("name")} ${o.text("phone")}")
                    Text("🕒 ${orderDate(o)}")
                    AssignCourier(o, couriers)
                    TextButton({ closed = closed + o.id }) { Text("🗑️ مسح التنبيه") }
                }
            }
        }
    }
}