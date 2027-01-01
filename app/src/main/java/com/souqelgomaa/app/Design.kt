package com.souqelgomaa.app

import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.firestore.DocumentSnapshot

private val SECTIONS = listOf("ship", "tiles", "banner", "cats", "products", "offerstrip", "offers", "promos", "ads",
    "offersbanner", "food", "banner2", "tall1")

// إعدادات المتجر: بتتغير من لوحة المدير وتظهر فورًا من غير تحديث التطبيق
object Config {
    var name by mutableStateOf("سوق الجمعة")
    var logo by mutableStateOf(LOGO)
    var phone by mutableStateOf("01008409868")
    var whatsapp by mutableStateOf("01008409868")
    var landline by mutableStateOf("0553839105")
    var about by mutableStateOf("سوق الجمعة: كل احتياجاتك في مكان واحد مع توصيل للمنزل.")
    var slides by mutableStateOf(listOf<String>())
    var slides2 by mutableStateOf(listOf<String>())
    var order by mutableStateOf(SECTIONS)
    var hidden by mutableStateOf(listOf<String>())
    var texts by mutableStateOf(mapOf<String, String>())
    var links by mutableStateOf(listOf<Map<String, String>>())
    fun t(key: String, default: String) = texts[key]?.takeIf { it.isNotBlank() } ?: default
    fun shows(key: String) = key !in hidden

    fun start() {
        db.collection("settings").document("store").addSnapshotListener { d, _ ->
            if (d == null || !d.exists()) return@addSnapshotListener
            fun read(k: String, old: String) = d.getString(k)?.takeIf { it.isNotBlank() } ?: old
            fun list(k: String) = (d.get(k) as? List<*>)?.filterIsInstance<String>().orEmpty()
            name = read("name", name)
            logo = read("logo", LOGO)
            phone = read("phone", phone)
            whatsapp = read("whatsapp", whatsapp)
            landline = read("landline", landline)
            about = read("about", about)
            slides = list("slides")
            slides2 = list("slides2")
            texts = (d.get("texts") as? Map<*, *>)?.entries?.associate { "${it.key}" to "${it.value}" }.orEmpty()
            links = (d.get("links") as? List<*>)?.filterIsInstance<Map<*, *>>()
                ?.map { l -> l.entries.associate { "${it.key}" to "${it.value}" } }.orEmpty()
            hidden = list("hidden")
            val saved = list("order3").filter { it in SECTIONS }
            order = saved + SECTIONS.filter { it !in saved }
            d.getString("color")?.let { it.uppercase() }?.takeIf { it !in listOf("0F4D36", "006B4F") }?.toLongOrNull(16)?.let { Green = Color(0xFF000000 or it) }
        }
    }
}

@Composable
fun SouqSections(open: (String) -> Unit, go: (String) -> Unit) {
    Column {
        // كل الأجزاء بتترتب وتتخفي من صفحة التصميم
        Config.order.filter { it !in Config.hidden }.forEach { key ->
            when (key) {
                "ship" -> {
                    val over = Config.texts["freeShipOver"].orEmpty()
                    if (over.isNotBlank()) Text("🚚  شحن مجاني للطلبات أكثر من $over ج.م",
                        Modifier.fillMaxWidth().padding(8.dp).background(Peach, RoundedCornerShape(14.dp)).padding(14.dp),
                        color = Color(0xFF9A3412), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                "tiles" -> AdTiles(open) { go(it) }
                "banner" -> if (Config.slides.isEmpty()) DesignBanner(go) else HeroBanner(go)
                "cats" -> CircleCategories(go)
                "offerstrip" -> OfferStrip(go)
                "products" -> HomeProducts(open, go)
                "ads" -> HomeAds(open)
                "offers" -> TodayOffers(open, go)
                "promos" -> PromoCards(go)
                "banner2" -> LowerBanner { go("all") }
                "offersbanner" -> OffersBanner { go("list/offers") }
                "tall1" -> TallBanners(go)
                "food" -> Food { go("food") }
            }
        }
    }
}

// إعلانات المدير: بتظهر لحد وقت انتهائها
@Composable
private fun HomeAds(open: (String) -> Unit) {
    var ads by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").whereEqualTo("active", true)
            .addSnapshotListener { s, _ -> if (s != null) ads = s.documents }
        onDispose { l.remove() }
    }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
    Column {
        ads.filter { it.getString("slot").orEmpty() !in listOf("food", "cats") }.forEach { a ->
            val left = ((a.getTimestamp("endAt")?.toDate()?.time ?: 0L) - now) / 1000
            val start = a.getTimestamp("createdAt")?.toDate()?.time
            val end = a.getTimestamp("endAt")?.toDate()?.time ?: 0L
            val total = if (start != null && end > start) (end - start) / 1000 else left
            val progress by animateFloatAsState((left.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f),
                tween(1000, easing = LinearEasing), label = "ad")
            if (left > 0) Card(Modifier.fillMaxWidth().padding(6.dp).clickable { open(a.text("productId")) }, shape = RoundedCornerShape(20.dp)) {
                Box(Modifier.fillMaxWidth().height(180.dp), Alignment.BottomCenter) {
                    AsyncImage(a.text("image"), a.text("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Text(a.text("title"), Modifier.padding(10.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 18.dp, vertical = 6.dp),
                        color = Color.White, fontSize = 17.sp)
                }
                if (a.text("merchantName").isNotEmpty()) Column(Modifier.padding(10.dp)) {
                    Text("🏪 ${a.text("merchantName")} — خصم ${a.text("discount")}%")
                    Text(a.text("details"))
                    val context = androidx.compose.ui.platform.LocalContext.current
                    if (a.text("video").startsWith("http")) androidx.compose.material3.TextButton({ context.view(a.text("video")) }) { Text("▶ شاهد الفيديو") }
                }
                LinearProgressIndicator(progress = { progress }, color = Color(0xFFD32F2F),
                    modifier = Modifier.fillMaxWidth().height(6.dp))
            }
        }
    }
}

// المنتجات اللي المدير عامل عليها خصم
@Composable
private fun HomeOffers(open: (String) -> Unit) {
    val offers = Store.products.filter { it.sale < it.price }
    if (offers.isEmpty()) return
    Text(Config.t("offers", "🔥 العروض"), Modifier.padding(start = 12.dp, top = 8.dp), fontSize = 20.sp)
    LazyRow(contentPadding = PaddingValues(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(offers, key = { it.id }) { p ->
            Card(Modifier.width(140.dp).clickable { open(p.id) }) {
                ProductImage(p.image, p.name, Modifier.fillMaxWidth().height(100.dp), contentScale = ContentScale.Crop)
                Column(Modifier.padding(8.dp)) {
                    Text(p.name, maxLines = 1)
                    Text("${p.sale} ج.م", color = Color(0xFFD32F2F))
                    Badge { Text("خصم ${Math.round((1 - p.sale / p.price) * 100)}%") }
                }
            }
        }
    }
}

@Composable
fun Stars(n: Int) = Text(if (n <= 0) "☆☆☆☆☆" else "★".repeat(n.coerceAtMost(5)) + "☆".repeat(5 - n.coerceAtMost(5)),
    color = Gold, fontSize = 14.sp)
// منتجات الرئيسية، والمدير يقدر يطلعها فوق أو ينزلها تحت
@Composable
private fun HomeProducts(open: (String) -> Unit, go: (String) -> Unit) {
    val list = byDemand(Store.products.filter(::inStore), popularity())
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("● ", color = Green, fontSize = 12.sp)
        Text(Config.t("products", "المنتجات"), Modifier.weight(1f), fontSize = 20.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
        Text("عرض الكل ←", Modifier.clickable { go("all") }, color = Green, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list.take(10), key = { it.id }) { HomeCard(it, open, Modifier.width(165.dp)) }
    }
}
@Composable
private fun HomeCard(p: Product, open: (String) -> Unit, modifier: Modifier) =
    androidx.compose.material3.Card(modifier.pressScale().clickable { open(p.id) }, shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(8.dp)) {
            androidx.compose.foundation.layout.Box {
                ProductImage(p.image, p.name, Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White), contentScale = ContentScale.Fit)
                ProductBadges(p, Modifier.align(androidx.compose.ui.Alignment.TopStart))
            }
            Text(p.name, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Row(Modifier.weight(1f), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                    Text("${p.sale} ج.م", fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, color = Green)
                    if (p.sale < p.price) Text("${p.price}", fontSize = 9.sp, maxLines = 1, color = Color.Gray,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
                }
                CartButton(p)
            }
        }
    }