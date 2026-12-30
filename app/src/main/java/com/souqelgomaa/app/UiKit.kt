package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun arabicDigits(s: String) = buildString { s.forEach { append(if (it in '0'..'9') '\u0660' + (it - '0') else it) } }

// كل كتابة في التطبيق بتظهر أرقامها عربي
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip, maxLines: Int = Int.MAX_VALUE, style: TextStyle = LocalTextStyle.current
) = androidx.compose.material3.Text(text = arabicDigits(text), modifier = modifier, color = color, fontSize = fontSize,
    fontWeight = fontWeight, textDecoration = textDecoration, textAlign = textAlign, overflow = overflow,
    maxLines = maxLines, style = style)

@Composable
fun PopupHeader(title: String, close: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF12945F), Color(0xFF006B4F)))).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(title, Modifier.weight(1f), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { close() }, Alignment.Center) {
        Text("✕", color = Color.White, fontSize = 18.sp)
    }
}