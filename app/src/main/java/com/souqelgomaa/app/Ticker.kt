package com.souqelgomaa.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdTicker() {
    val text = Config.texts["tickerText"].orEmpty().trim()
    if (text.isEmpty() || !Config.shows("ticker")) return
    Text("📢  $text", Modifier.fillMaxWidth().background(Green).padding(vertical = 6.dp).basicMarquee(iterations = Int.MAX_VALUE),
        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}
