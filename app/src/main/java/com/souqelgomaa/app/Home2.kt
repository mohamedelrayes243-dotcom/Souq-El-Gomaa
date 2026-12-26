@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

val Sun = Color(0xFFFFD21F)
var headerQuery by mutableStateOf("")

// الشريط العلوي الجديد + البحث
@Composable
fun TopBar(back: (() -> Unit)?, go: (String) -> Unit, route: String, counts: Map<String, Int>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(back) { Text("➡️") }
        else Text("📍 ${Config.t("city", "الشرقية")}", Modifier.padding(6.dp), color = Color.White, fontSize = 13.sp)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🛍️ ${Config.name}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(Config.t("subtitle", "كل احتياجاتك في مكان واحد"), color = Color.White, fontSize = 11.sp, maxLines = 1)
        }
        IconButton({ dark = !dark; Prefs.save() }) { Text(if (dark) "☀️" else "🌙") }
        listOf("messages" to "💬", "notifications" to "🔔").forEach { (r, icon) ->
            val n = counts[r] ?: 0
            IconButton({ go(r) }) {
                BadgedBox(badge = { if (n > 0) Badge(containerColor = Color(0xFFD32F2F), contentColor = Color.White) { Text("$n") } }) {
                    Text(icon, fontSize = 20.sp)
                }
            }
        }
    }
    if (route == "home" && Config.shows("search")) OutlinedTextField(headerQuery, { headerQuery = it },
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), singleLine = true,
        shape = RoundedCornerShape(16.dp), placeholder = { Text("ابحث عن منتج أو قسم ...") }, leadingIcon = { Text("🔍") },
        trailingIcon = { if (headerQuery.isNotEmpty()) TextButton({ headerQuery = "" }) { Text("✕") } else VoiceButton { headerQuery = it } },
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface))
}

@Composable
fun SunButton(text: String, onClick: () -> Unit) = Button(onClick, shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color(0xFF0B3D2E))) {
    Text(text, fontWeight = FontWeight.Bold)
}

@Composable
fun HeroBanner(shop: () -> Unit) {
    val c = LocalContext.current
    val local = remember { c.assets.list("slides")?.sorted().orEmpty().map { "file:///android_asset/slides/$it" } }
    val slides = Config.slides.ifEmpty { local }
    var i by remember { mutableStateOf(0) }
    LaunchedEffect(slides.size) { while (slides.size > 1) { kotlinx.coroutines.delay(3500); i = (i + 1) % slides.size } }
    Box(Modifier.fillMaxWidth().height(200.dp).padding(8.dp).clip(RoundedCornerShape(20.dp)).background(Green)) {
        slides.getOrNull(i % maxOf(slides.size, 1))?.let {
            AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (Config.shows("heroText")) Column(Modifier.align(Alignment.CenterStart).padding(14.dp)) {
            Text(Config.t("heroTitle", "عروض هائلة"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(Config.t("heroSub", "في سوق الجمعة"), color = Sun, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            SunButton(Config.t("bannerButton", "تسوق الآن ←"), shop)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(slides.size) { n ->
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (n == i) Color.White else Color.White.copy(alpha = 0.4f)))
            }
        }
    }
}

@Composable
private fun Tile(icon: String, name: String, image: String = "", onClick: () -> Unit) {
    Card(Modifier.width(84.dp).clickable { onClick() }, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp), Alignment.Center) {
                if (image.isNotEmpty()) AsyncImage(image, name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text(icon.ifEmpty { "🛍️" }, fontSize = 32.sp)
            }
            Text(name, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun CategoryTiles(go: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Tile("🔲", "كل الأقسام") { go("cats") } }
        items(Store.categories.filter { it.parent.isEmpty() }, key = { it.id }) { k -> Tile(k.icon, k.name, k.image) { go("cat/${k.id}") } }
        item { Tile("🍽️", "المطاعم") { go("food") } }
        item { Tile("📦", "طلباتي") { go("orders") } }
        items(Config.links) { l -> Tile(l["icon"].orEmpty(), l["title"].orEmpty()) { go(l["route"].orEmpty()) } }
    }
}

@Composable
private fun DealCard(p: Product, open: (String) -> Unit) {
    Card(Modifier.width(132.dp).clickable { open(p.id) }, shape = RoundedCornerShape(16.dp)) {
        Box {
            AsyncImage(p.image, p.name, Modifier.fillMaxWidth().height(110.dp).padding(6.dp), contentScale = ContentScale.Fit)
            if (p.sale < p.price && p.price > 0) Badge(Modifier.padding(6.dp), containerColor = Color(0xFFD32F2F), contentColor = Color.White) {
                Text("-${Math.round((1 - p.sale / p.price) * 100)}%")
            }
        }
        Column(Modifier.padding(8.dp)) {
            Text(p.name, maxLines = 1, fontSize = 13.sp)
            Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(if (p.sale < p.price) "${p.price} ج.م" else " ", fontSize = 11.sp, textDecoration = TextDecoration.LineThrough)
            Button({ addToCart(p) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color(0xFF0B3D2E))) { Text("🛒") }
        }
    }
}

@Composable
private fun Shelf(title: String, list: List<Product>, open: (String) -> Unit, all: () -> Unit) {
    if (list.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        TextButton(all) { Text("عرض الكل ←") }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list.take(10), key = { it.id }) { DealCard(it, open) }
    }
}

@Composable
fun TodayOffers(open: (String) -> Unit, go: (String) -> Unit) =
    Shelf(Config.t("offers", "⚡ عروض اليوم"), Store.products.filter { inStore(it) && it.sale < it.price }, open) { go("all") }

@Composable
fun BestSellers(open: (String) -> Unit, go: (String) -> Unit) =
    Shelf(Config.t("best", "🔥 الأكثر مبيعاً"), byDemand(Store.products.filter(::inStore), popularity()), open) { go("all") }

@Composable
fun PromoCards(go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(Sun, Config.t("promo1", "خصومات تصل إلى 70%"), "all"),
            Triple(Green, Config.t("promo2", "🚚 توصيل سريع لباب البيت"), "about")).forEach { (color, text, target) ->
            Card(Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(containerColor = color)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ink = if (color == Sun) Color(0xFF0B3D2E) else Color.White
                    Text(text, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (target == "all") Button({ go("all") }) { Text("تسوق الآن ←") }
                    else SunButton("خدمة العملاء ←") { go("support") }
                }
            }
        }
    }
}

// تعديل شكل المتجر من لوحة المدير
@Composable
fun NewLookSettings(save: (Map<String, Any>) -> Unit) {
    Text("🎨 الواجهة الجديدة")
    listOf("city" to "المدينة اللي فوق", "subtitle" to "الجملة تحت الاسم", "heroTitle" to "عنوان البانر",
        "heroSub" to "السطر التاني في البانر", "bannerButton" to "زرار البانر", "offers" to "عنوان عروض اليوم",
        "best" to "عنوان الأكثر مبيعاً", "promo1" to "الكارت الأصفر", "promo2" to "الكارت الأخضر").forEach { (key, label) ->
        var v by remember(Config.texts[key]) { mutableStateOf(Config.texts[key].orEmpty()) }
        Field(v, label) { v = it }
        TextButton({ save(mapOf("texts" to mapOf(key to v.trim()))) }) { Text("حفظ $label") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("الكلام فوق صور البانر", Modifier.weight(1f))
        Switch(Config.shows("heroText"), { on ->
            save(mapOf("hidden" to if (on) Config.hidden - "heroText" else Config.hidden + "heroText"))
        })
    }
}
