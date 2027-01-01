package com.souqelgomaa.app

// الملف ده جديد: حطه جنب باقي ملفات .kt

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import java.text.DateFormat
import java.util.Date

// ---------- 2) الإشعارات حسب الفئة ----------

enum class Audience(val label: String) {
    MERCHANTS("التجار"), COURIERS("المناديب"), CUSTOMERS("العملاء"), ALL("الجميع")
}

fun sendToAudience(audience: Audience, title: String, body: String, done: (String) -> Unit) {
    val db = FirebaseFirestore.getInstance()
    val queries = buildList {
        if (audience == Audience.MERCHANTS || audience == Audience.ALL)
            add(db.collection("staff").whereEqualTo("role", "merchant").get())
        if (audience == Audience.COURIERS || audience == Audience.ALL)
            add(db.collection("couriers").get())
        if (audience == Audience.CUSTOMERS || audience == Audience.ALL)
            add(db.collection("customers").get())
    }
    Tasks.whenAllSuccess<QuerySnapshot>(queries)
        .addOnSuccessListener { results ->
            val ids = results.flatMap { it.documents }.map { it.id }.distinct()
            if (ids.isEmpty()) { done("مفيش مستلمين"); return@addOnSuccessListener }
            val date = DateFormat.getDateTimeInstance().format(Date())
            val commits = ids.chunked(400).map { part ->
                val batch = db.batch()
                part.forEach { id ->
                    batch.set(
                        db.collection("notifications").document(),
                        mapOf(
                            "userId" to id, "title" to title, "body" to body,
                            "read" to false, "from" to "admin", "date" to date,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit()
            }
            Tasks.whenAll(commits)
                .addOnSuccessListener { done("اتبعت لـ ${ids.size}") }
                .addOnFailureListener { done("فشل الإرسال: ${it.message}") }
        }
        .addOnFailureListener { done("فشل: ${it.message}") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotifyAudience() {
    val context = LocalContext.current
    var audience by remember { mutableStateOf(Audience.ALL) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("إرسال إشعار", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Audience.values().forEach {
                FilterChip(selected = audience == it, onClick = { audience = it }, label = { Text(it.label) })
            }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("العنوان") })
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("نص الإشعار") })
        Button(
            enabled = !busy && title.isNotBlank() && body.isNotBlank(),
            onClick = {
                busy = true
                sendToAudience(audience, title.trim(), body.trim()) {
                    busy = false
                    Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("إرسال إلى ${audience.label}") }
    }
}

// ---------- 3) الشعار جنب الاسم ----------

@Composable
fun SouqLogo(path: String = "logo.png") { // أو "Home/logo.jpg"
    val context = LocalContext.current
    val bitmap = remember(path) {
        runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = "الشعار", modifier = Modifier.size(36.dp).clip(CircleShape))
        Spacer(Modifier.width(8.dp))
    }
}

// ---------- 4) تحديد الكل / الموافقة على الكل ----------

@Composable
fun ApproveAllBar(
    pendingIds: List<String>,
    selected: Set<String>,
    onSelected: (Set<String>) -> Unit,
    onApprove: (List<String>) -> Unit
) {
    if (pendingIds.isEmpty()) return
    val chosen = pendingIds.filter { it in selected }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = chosen.size == pendingIds.size,
            onCheckedChange = { onSelected(if (it) pendingIds.toSet() else emptySet()) }
        )
        Text("تحديد الكل", Modifier.weight(1f))
        Button(enabled = chosen.isNotEmpty(), onClick = { onApprove(chosen); onSelected(emptySet()) }) {
            Text(if (chosen.size == pendingIds.size) "الموافقة على الكل" else "موافقة (${chosen.size})")
        }
    }
}

// ---------- 6) زرار حسابي ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 4.dp
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(4.dp))
            Text("حسابي", fontWeight = FontWeight.Bold)
        }
    }
}