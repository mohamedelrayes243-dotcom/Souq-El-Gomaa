package com.souqelgomaa.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

var adminQ by mutableStateOf("")

// بحث الإدارة: أول ما تدوس يظهر الكل بالأبجدي
@Composable
fun AdminSearch(names: List<String>, set: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 10.dp)) {
        OutlinedTextField(adminQ, { adminQ = it; set(it); open = true }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("ابحث أو اختار") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { TextButton({ if (open) { open = false } else { adminQ = ""; set(""); open = true } }) { Text(if (open) "▲" else "▼") } })
        if (open) Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            names.filter { it.isNotBlank() && matches(adminQ, it) }.distinct().sorted().forEach { n ->
                Text(n, Modifier.fillMaxWidth().clickable { adminQ = n; set(n); open = false }.padding(12.dp))
            }
        }
    }
}

@Composable
fun MicIcon() = Canvas(Modifier.size(22.dp)) {
    val ink = Color(0xFF10233F)
    val u = size.width / 24f
    drawRoundRect(ink, Offset(9 * u, 2 * u), Size(6 * u, 12 * u), CornerRadius(3 * u))
    drawArc(ink, 0f, 180f, false, Offset(5 * u, 5 * u), Size(14 * u, 12 * u), style = Stroke(2 * u))
    drawLine(ink, Offset(12 * u, 17 * u), Offset(12 * u, 22 * u), 2 * u)
}

@Composable
fun TruckIcon(tint: Color) = Canvas(Modifier.size(36.dp)) {
    val u = size.width / 24f
    drawRect(tint, Offset(1 * u, 5 * u), Size(14 * u, 11 * u))
    drawRect(tint, Offset(16 * u, 9 * u), Size(7 * u, 7 * u))
    listOf(6f, 18f).forEach { drawCircle(tint, 2.8f * u, Offset(it * u, 18 * u)) }
}

// بنر طولي بعرض الشاشة
@Composable
fun TallBanners(go: (String) -> Unit) {
    val list = (1..6).filter { Config.shows("tall$it") && !Config.texts["tall${it}Image"].isNullOrBlank() }
    if (list.isEmpty()) return
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val loop = list.size >= 3
    LaunchedEffect(list.size) {
        while (loop) {
            kotlinx.coroutines.delay(3000)
            state.animateScrollToItem(state.firstVisibleItemIndex + 1)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        val width = (maxWidth - 12.dp) / 3
        androidx.compose.foundation.lazy.LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(if (loop) list.size * 1000 else list.size) { i ->
                val n = list[i % list.size]
                AsyncImage(Config.texts["tall${n}Image"], null, Modifier.width(width).aspectRatio(0.5f)
                    .clip(RoundedCornerShape(12.dp)).clickable { go(Config.texts["tall${n}Link"] ?: "all") }, contentScale = ContentScale.Crop)
            }
        }
    }
}