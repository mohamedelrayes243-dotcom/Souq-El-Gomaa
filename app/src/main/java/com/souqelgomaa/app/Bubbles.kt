package com.souqelgomaa.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun SmallBubble(icon: String, place: Modifier, badge: Int, open: () -> Unit) {
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    Box(place.navigationBarsPadding().padding(start = 10.dp, end = 10.dp, bottom = 90.dp)
        .absoluteOffset { IntOffset(x.toInt(), y.toInt()) }
        .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); x += drag.x; y += drag.y } }
        .clickable { open() }) {
        BadgedBox(badge = { if (badge > 0) Badge { Text("$badge") } }) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Green), Alignment.Center) { Text(icon, fontSize = 19.sp) }
        }
    }
}

// زرار التواصل مع المدير
@Composable
fun BoxScope.ChatBubble() {
    SmallBubble("💬", Modifier.align(Alignment.BottomEnd), 0) { sheet = "chat" }
}

// مساعد بسيط: بيدور في المنتجات بالاسم أو الوصف
@Composable
fun BoxScope.AssistantBubble() {
    var show by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    SmallBubble("🤖", Modifier.align(Alignment.BottomStart), 0) { show = true }

    if (show) Popup("🤖 المساعد", { show = false }) {
        var asked by remember { mutableStateOf("") }
        OutlinedTextField(q, { q = it; asked = "" }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
            placeholder = { Text("بتدور على إيه؟") }, leadingIcon = { Text("✨🔍") })
        YellowButton("ابحث") { asked = q.trim() }
        val word = asked
        if (word.isNotEmpty()) {
            val results = Store.products
                .filter { it.name.contains(word, true) || it.description.contains(word, true) }
                .take(10)
            if (results.isEmpty()) Text("ملقتش منتج بالاسم ده", Modifier.padding(12.dp))
            results.forEach { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text("${p.sale} ج.م") },
                    modifier = Modifier.clickable { show = false; sheet = "product:${p.id}" }
                )
            }
        }
    }
}