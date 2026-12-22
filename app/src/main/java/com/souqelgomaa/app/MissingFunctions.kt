package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

@Composable
fun SettingsButton() {
    var show by remember { mutableStateOf(false) }

    IconButton(onClick = { show = true }) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Filled.Menu,
            contentDescription = "الإعدادات"
        )
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("إعدادات التطبيق") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🐎 سوق الجمعة")
                    Text("متجرك الإلكتروني")
                    Text("الإصدار الأول")
                }
            },
            confirmButton = {
                TextButton(onClick = { show = false }) {
                    Text("إغلاق")
                }
            }
        )
    }
}

fun notify(target: String, message: String) {
    db.collection("notifications").add(
        mapOf(
            "targetRole" to target,
            "message" to message,
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
    )
}

fun ar(status: String): String {
    return when (status.lowercase()) {
        "pending" -> "قيد الانتظار"
        "confirmed" -> "تم التأكيد"
        "processing" -> "جاري التجهيز"
        "shipped" -> "تم الشحن"
        "delivered" -> "تم التسليم"
        "cancelled" -> "ملغي"
        "completed" -> "مكتمل"
        else -> status
    }
}

@Composable
fun Notes() {
    val user = auth.currentUser

    var notes by remember {
        mutableStateOf(listOf<DocumentSnapshot>())
    }

    var content by remember {
        mutableStateOf("")
    }

    var busy by remember {
        mutableStateOf(false)
    }

    DisposableEffect(user?.uid) {
        if (user == null) {
            notes = emptyList()
            onDispose { }
        } else {
            val listener = db.collection("notes")
                .whereEqualTo("userId", user.uid)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        notes = snapshot.documents.sortedByDescending {
                            it.getTimestamp("createdAt")
                                ?.toDate()
                                ?.time ?: 0L
                        }
                    }
                }

            onDispose {
                listener.remove()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "ملاحظاتي",
            style = MaterialTheme.typography.headlineSmall
        )

        if (user == null) {
            Text("سجل الدخول أولاً لعرض ملاحظاتك.")
        } else {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("اكتب ملاحظتك") },
                minLines = 3
            )

            Button(
                onClick = {
                    if (content.isNotBlank() && !busy) {
                        busy = true

                        db.collection("notes").add(
                            mapOf(
                                "userId" to user.uid,
                                "content" to content.trim(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).addOnSuccessListener {
                            content = ""
                            busy = false
                        }.addOnFailureListener {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = content.isNotBlank() && !busy
            ) {
                Text(
                    if (busy) "جاري الحفظ..."
                    else "حفظ الملاحظة"
                )
            }

            if (notes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("لا توجد ملاحظات حتى الآن")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        notes,
                        key = { it.id }
                    ) { note ->

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    note.getString("content") ?: ""
                                )

                                TextButton(
                                    onClick = {
                                        db.collection("notes")
                                            .document(note.id)
                                            .delete()
                                    }
                                ) {
                                    Text("حذف")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
