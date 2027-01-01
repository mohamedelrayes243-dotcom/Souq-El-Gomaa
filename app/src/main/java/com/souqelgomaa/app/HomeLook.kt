package com.souqelgomaa.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

// ألوان الهوية الجديدة
val Brand = Color(0xFFE8591F)
val Navy = Color(0xFF14213F)
val NavyDeep = Color(0xFF0B1530)
val Peach = Color(0xFFFDEFE7)

fun asset(name: String) = "file:///android_asset/Home/$name.jpg"

// الهيدر الكحلي بتاع الصفحة الرئيسية
@Composable
fun HomeHeader(go: (String) -> Unit, counts: Map<String, Int>) {
    val window = (LocalContext.current as? ComponentActivity)?.window
    val view = LocalView.current
    DisposableEffect(dark) {
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = !dark }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
        .background(Brush.linearGradient(listOf(NavyDeep, Color(0xFF1D2C55)))).statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (Config.shows("hdr:logo")) {
                AsyncImage(asset("logo"), null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.padding(horizontal = 8.dp)) {
                    Row {
                        Text(Config.name.substringBefore(" "), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(" " + Config.name.substringAfter(" ", ""), color = Color(0xFFFF8A50), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                    Text("Souq El Gomaa", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            if (Config.shows("hdr:theme")) IconButton({ dark = !dark; Prefs.save() }, Modifier.size(38.dp)) {
                Text(if (dark) "☀" else "☾", color = Color.White, fontSize = 22.sp)
            }
            listOf("notifications" to Icons.Filled.Notifications, "messages" to Icons.Filled.Email)
                .filter { Config.shows("hdr:${it.first}") }.forEach { (r, icon) ->
                    IconButton({ go(r) }, Modifier.size(38.dp)) {
                        val n = counts[r] ?: 0
                        BadgedBox(badge = { if (n > 0) Badge(containerColor = Brand, contentColor = Color.White) { Text("$n") } }) {
                            Icon(icon, r, tint = Color.White)
                        }
                    }
                }
            Column(Modifier.clickable { go("settings") }.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(40.dp).shadow(4.dp, CircleShape).background(Brand, CircleShape)
                    .border(2.dp, Color.White, CircleShape), Alignment.Center) {
                    Icon(Icons.Filled.Person, "حسابي", Modifier.size(28.dp), tint = Color.White)
                }
                Text("حسابي", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (Config.shows("search")) TextField(headerQuery, { headerQuery = it },
            Modifier.fillMaxWidth().padding(top = 10.dp), singleLine = true, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("ابحث عن منتجاتك المفضلة...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (headerQuery.isNotEmpty()) TextButton({ headerQuery = "" }) { Text("✕") } else VoiceButton { headerQuery = it } },
            colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
    }
}

// بانر العروض (بيظهر لو المدير مضافش صور)
@Composable
fun DesignBanner(go: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(180.dp).clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFFF6A1F), Color(0xFFC94312))))
        .clickable { go("list/offers") }) {
        // أول عنصر بيبقى على اليمين
        Column(Modifier.weight(1f).fillMaxHeight().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text("عروض استثنائية", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text("على أحدث المنتجات", color = Color.White, fontSize = 13.sp)
            Text("خصومات حتى 70%", color = Color(0xFFFFE08A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(Config.t("bannerButton", "تسوق الآن ←"), Modifier.clip(CircleShape).background(Color.White)
                .padding(horizontal = 20.dp, vertical = 8.dp), color = Color(0xFFB23A0C), fontWeight = FontWeight.Bold)
        }
        AsyncImage(asset("hero"), null, Modifier.weight(0.85f).fillMaxHeight(), contentScale = ContentScale.Crop)
    }

private fun categoryArt(name: String): String = listOf(
    "رجال" to "men", "حريم" to "women", "نسا" to "women", "أحذي" to "shoes", "احذي" to "shoes", "برفان" to "perfume",
    "برفيوم" to "perfume", "عطور" to "perfume", "كسسوار" to "acc", "مطبخ" to "kitchen", "كهربا" to "appliances",
    "رياض" to "sport", "أطفال" to "sport", "اطفال" to "sport", "كمبيوتر" to "computer", "لاب" to "computer",
    "إلكترون" to "electronics", "الكترون" to "electronics").firstOrNull { it.first in name }?.let { asset(it.second) }.orEmpty()

// الأقسام الدائرية: ٥ في كل صف
@Composable
fun CircleCategories(go: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    sortedCategories().filter { Config.shows("tile:${it.id}") }.take(10).chunked(5).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { k ->
                val art = Config.texts["tileImage:${k.id}"].orEmpty().ifEmpty { k.image }.ifEmpty { categoryArt(k.name) }
                Column(Modifier.weight(1f).clickable { go("cat/${k.id}") }.padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).border(2.dp, Color(0xFFFF8A50), CircleShape)
                        .padding(4.dp).clip(CircleShape).background(Color.White), Alignment.Center) {
                        if (art.isNotEmpty()) AsyncImage(art, k.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Text(k.icon.ifEmpty { "🛍️" }, fontSize = 28.sp)
                    }
                    Text(k.name, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onBackground)
                }
            }
            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// الشريط السفلي وفي النص زر عروض الجمعة
@Composable
fun SouqBottomBar(items: List<Triple<String, String, String>>, route: String, go: (String) -> Unit) =
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
        val root = LocalView.current
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
            items.forEach { (r, base, emoji) ->
                val label = Config.t("tab:$r", base)
                val ink = if (route == r) Brand else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.weight(1f).onGloballyPositioned {
                    if (r == "favs" || r == "cart") {
                        val screen = IntArray(2).also { a -> root.getLocationOnScreen(a) }
                        val spot = it.positionInWindow() + androidx.compose.ui.geometry.Offset(screen[0] + it.size.width / 2f, screen[1] + it.size.height / 3f)
                        if (r == "cart") FlyHeart.cartTarget = spot else FlyHeart.target = spot
                    }
                }.clickable { Haptic.tap(); go(r) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (r == "friday") Box(Modifier.size(54.dp).shadow(10.dp, CircleShape, spotColor = Brand)
                        .background(Navy, CircleShape).border(4.dp, Color.White, CircleShape), Alignment.Center) { Text("🔥", fontSize = 24.sp) }
                    else {
                        val count = if (r == "cart") Store.cart.size else if (r == "favs") Store.favs.size else panelCount(r)
                        val vector: ImageVector? = when (r) {
                            "home" -> Icons.Filled.Home; "cart" -> Icons.Outlined.ShoppingCart; "favs" -> Icons.Filled.FavoriteBorder
                            else -> null
                        }
                        BadgedBox(modifier = Modifier.height(26.dp), badge = { if (count > 0) Badge(containerColor = Brand, contentColor = Color.White) { Text("$count") } }) {
                            if (vector != null) Icon(vector, label, tint = ink)
                            else Text(if (r == "cats") "▦" else emoji, color = ink, fontSize = 20.sp)
                        }
                    }
                    Text(label, color = ink, fontSize = 11.sp, maxLines = 1, fontWeight = if (route == r) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }