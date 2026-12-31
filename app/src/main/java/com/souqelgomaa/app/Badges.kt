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
@OptIn(ExperimentalLayoutApi::class)
fun ProductBadges(p: Product, modifier: Modifier = Modifier) = FlowRow(modifier.padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val off = p.sale < p.price && p.price > 0
    val red = Color(0xFFD32F2F)
    val tags = listOfNotNull(
        (Config.t("badgeBest", "الأكثر مبيعاً") to Color(0xFFFFCA28)).takeIf { p.extra["isBest"] == "true" && Config.shows("badge:best") },
        (Config.t("badgeNew", "وصل حديثاً") to Color(0xFF0F4D36)).takeIf { p.extra["isNew"] == "true" && Config.shows("badge:new") },
        (Config.t("badgeToday", "عرض اليوم") to red).takeIf { p.extra["isToday"] == "true" && Config.shows("badge:today") },
        ("أعلى سعراً" to Color(0xFF5E35B1)).takeIf { p.extra["isTop"] == "true" },
        ("أقل سعراً" to Color(0xFF00796B)).takeIf { p.extra["isLow"] == "true" },
        if (off && Config.shows("badge:sale")) "خصم ${Math.round((1 - p.sale / p.price) * 100)}%" to red else null)
    tags.forEach { (label, color) ->
        Text(label, Modifier.clip(RoundedCornerShape(50)).background(color)
            .clickable { when (color) { Color(0xFFFFCA28) -> TagPage.go("tag/best"); Color(0xFF0F4D36) -> TagPage.go("tag/new"); red -> TagPage.go("list/offers") } }.padding(horizontal = 6.dp),
            color = if (color == Color(0xFFFFCA28)) Color.Black else Color.White, fontSize = 10.sp)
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

@Composable
fun OffersBanner(open: () -> Unit) {
    val picture = Config.texts["offersImage"].orEmpty()
    if (picture.isNotEmpty()) coil.compose.AsyncImage(picture, "عروض اليوم", Modifier.fillMaxWidth().padding(8.dp).clickable { open() })
    else androidx.compose.material3.Card(Modifier.fillMaxWidth().padding(8.dp).clickable { open() }, shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("🔥 " + Config.t("offers", "عروض اليوم"), Modifier.weight(1f), fontSize = 22.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("تسوق الآن ←", Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF0F4D36)).padding(horizontal = 18.dp, vertical = 10.dp), color = Color.White)
        }
    }
}
