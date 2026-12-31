package com.souqelgomaa.app

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// أكتر 6 منتجات مبيعاً، بتتحدث من popularity()
object Top { var ids by mutableStateOf(setOf<String>()) }

@Composable
fun ProductBadges(p: Product, modifier: Modifier = Modifier) = Column(modifier.padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val new = p.createdAt > 0 && System.currentTimeMillis() / 1000 - p.createdAt < 14 * 86400
    val tags = listOfNotNull(
        if (p.id in Top.ids) "الأكثر مبيعاً" to Color(0xFFFFCA28) else if (new) "وصل حديثاً" to Color(0xFF00684A) else null,
        if (p.sale < p.price) "عرض" to Color(0xFFD32F2F) else null)
    tags.forEach { (label, color) ->
        Text(label, Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 6.dp),
            color = if (color == Color(0xFFFFCA28)) Color.Black else Color.White, fontSize = 9.sp)
    }
}

@Composable
fun MainTiles(go: (String) -> Unit) = Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(Triple("food", "🍔", "المطاعم"), Triple("market", "🧺", "سوبر ماركت"), Triple("cats", "🎧", "الأقسام")).forEach { (route, icon, label) ->
        androidx.compose.material3.Card(Modifier.weight(1f).clickable { Haptic.tap(); go(route) }, shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Text(icon, fontSize = 40.sp)
                Text(label, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun CartButton(p: Product) = androidx.compose.foundation.layout.Box(
    Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFFE9EBEC))
        .clickable { addToCart(p) }, contentAlignment = androidx.compose.ui.Alignment.Center) {
    androidx.compose.material3.Icon(Icons.Outlined.ShoppingCart, "أضف للسلة", Modifier.size(19.dp), tint = Color(0xFF4A4F52))
}
