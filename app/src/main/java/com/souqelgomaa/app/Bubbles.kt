package com.souqelgomaa.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// زرار التواصل مع المدير: بيفتح شاشة SouqChat الموجودة
@Composable
fun BoxScope.ChatBubble() {
    FloatingActionButton(
        onClick = { sheet = "chat" },
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
            .padding(end = 16.dp, bottom = 96.dp)
    ) { Text("💬", fontSize = 22.sp) }
}

// مساعد بسيط: بيدور في المنتجات بالاسم أو الوصف
@Composable
fun BoxScope.AssistantBubble() {
    var show by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }

    FloatingActionButton(
        onClick = { show = true },
        modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding()
            .padding(start = 16.dp, bottom = 96.dp)
    ) { Text("🤖", fontSize = 22.sp) }

    if (show) Popup("🤖 المساعد", { show = false }) {
        Field(q, "بتدور على إيه؟") { q = it }
        val word = q.trim()
        if (word.isNotEmpty()) {
            val results = Store.products
                .filter { it.name.contains(word, true) || it.description.contains(word, true) }
                .take(10)
            if (results.isEmpty()) Text("ملقتش منتج بالاسم ده", Modifier.padding(12.dp))
            results.forEach { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text("${p.sale} ج.م") },
                    modifier = Modifier.clickable {
                        show = false
                        sheet = "product:${p.id}"
                    }
                )
            }
        }
    }
}
