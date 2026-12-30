@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Email
import androidx.compose.foundation.layout.aspectRatio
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
            var name by remember { mutableStateOf(auth.currentUser?.displayName.orEmpty()) }
            DisposableEffect(Unit) {
                val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { name = it.currentUser?.displayName.orEmpty() }
                auth.addAuthStateListener(l)
                onDispose { auth.removeAuthStateListener(l) }
            }
            LaunchedEffect(route) { name = auth.currentUser?.displayName.orEmpty() }
            var photo by remember { mutableStateOf("") }
            val uid = auth.currentUser?.uid
            DisposableEffect(uid) {
                val l = uid?.let { db.collection("customers").document(it).addSnapshotListener { d, _ -> photo = d?.getString("photo").orEmpty() } }
                onDispose { l?.remove() }
            }
            val picture: Any? = remember(photo, uid) {
                if (photo.isNotEmpty()) android.util.Base64.decode(photo, android.util.Base64.DEFAULT) else auth.currentUser?.photoUrl
            }
            Row(Modifier.clickable { go("settings") }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFEFF1F1)), contentAlignment = Alignment.Center) {
                    if (auth.currentUser != null && picture != null) AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Filled.Person, null, tint = Color.Black)
                }
                Text(if (auth.currentUser == null) "حسابي" else name.ifBlank { "حسابي" }, Modifier.widthIn(max = 80.dp).padding(horizontal = 4.dp),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🛍️ سوق الجمعة", color = Green, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("– Souq El Gomaa –", fontSize = 10.sp, maxLines = 1)
        }
        ThemeButton()
        listOf("messages" to Icons.Filled.Email, "notifications" to Icons.Filled.Notifications).forEach { (r, icon) ->
            val n = counts[r] ?: 0
            IconButton({ go(r) }) {
                BadgedBox(badge = { if (n > 0) Badge(containerColor = Color(0xFFD32F2F), contentColor = Color.White) { Text("$n") } }) {
                    Icon(icon, r, tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    if (route == "home" && Config.shows("search")) OutlinedTextField(headerQuery, { headerQuery = it },
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp), singleLine = true,
        shape = RoundedCornerShape(50), placeholder = { Text("ابحث عن منتجاتك المفضلة...") }, leadingIcon = { Icon(Icons.Filled.Search, null, tint = Color(0xFF10233F)) },
        trailingIcon = { if (headerQuery.isNotEmpty()) TextButton({ headerQuery = "" }) { Text("✕") } else VoiceButton { headerQuery = it } },
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.background,
            unfocusedContainerColor = MaterialTheme.colorScheme.background, unfocusedBorderColor = Color(0xFFDADDDD)))
}

@Composable
fun SunButton(text: String, onClick: () -> Unit) = Button(onClick, shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color(0xFF0B3D2E))) {
    Text(text, fontWeight = FontWeight.Bold)
}

@Composable
fun HeroBanner(go: (String) -> Unit) {
    val c = LocalContext.current
    // الصورة الأساسية بتظهر بس لو المدير مضافش صور
    // الصورة بتختفي لوحدها لما مدتها تخلص
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15000); now = System.currentTimeMillis() } }
    val slides = Config.slides.filter { (Config.texts["end|$it"]?.toLongOrNull() ?: Long.MAX_VALUE) > now }.ifEmpty { listOf("") }
    var i by remember { mutableStateOf(0) }
    LaunchedEffect(slides.size) { while (slides.size > 1) { kotlinx.coroutines.delay(3500); i = (i + 1) % slides.size } }
    Box(Modifier.fillMaxWidth().padding(8.dp).aspectRatio(2.1f).clip(RoundedCornerShape(20.dp)).background(Green)
        .clickable { go(Config.texts["link|${slides[i % slides.size]}"].orEmpty().ifEmpty { "all" }) }) {
        slides.getOrNull(i % maxOf(slides.size, 1))?.let {
            AsyncImage(if (it.isEmpty()) Images.hero else it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (Config.shows("heroButton")) Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 6.dp)) {
            SunButton(Config.t("bannerButton", "تسوق العرض ←")) { go(Config.texts["link|${slides[i % slides.size]}"].orEmpty().ifEmpty { "all" }) }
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
    Card(Modifier.width(68.dp).clickable { onClick() }, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(42.dp), Alignment.Center) {
                if (image.isNotEmpty()) AsyncImage(image, name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text(icon.ifEmpty { "🛍️" }, fontSize = 32.sp)
            }
            Text(name, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun CategoryTiles(go: (String) -> Unit) {
    val main = sortedCategories().filter { Config.shows("tile:${it.id}") }.take(4)
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (main.map { Triple(it.name, Config.texts["tileImage:${it.id}"].orEmpty().ifEmpty { it.image } to it.icon, "cat/${it.id}") } +
            Triple("المزيد", "" to "▦", "cats")).forEach { (name, art, route) ->
            Card(Modifier.weight(1f).height(96.dp).clickable { go(route) }, shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(3.dp)) {
                Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (art.first.isNotEmpty()) AsyncImage(art.first, name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else Text(art.second, fontSize = 30.sp, color = Green)
                    }
                    Text(name, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun DealCard(p: Product, open: (String) -> Unit, modifier: Modifier = Modifier.width(108.dp)) {
    val offer = p.sale < p.price && p.price > 0
    Card(modifier.pressScale().clickable { open(p.id) }, shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
                ProductImage(p.image, p.name, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
                ProductBadges(p, Modifier.align(Alignment.TopStart))
                if (offer) Text("-${Math.round((1 - p.sale / p.price) * 100)}%", Modifier.align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(50)).background(Color(0xFFD32F2F)).padding(horizontal = 5.dp), color = Color.White, fontSize = 10.sp)
            }
            Text(p.name, maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(p.description.ifBlank { " " }, fontSize = 10.sp, color = Color.Gray, maxLines = 2, minLines = 2,
                lineHeight = 13.sp, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            ShopLine(p)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${p.sale} ج.م", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(if (offer) "${p.price} ج.م" else " ", fontSize = 10.sp, color = Color.Gray, maxLines = 1,
                        textDecoration = TextDecoration.LineThrough)
                }
                Button({ addToCart(p) }, Modifier.size(32.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color(0xFF0B3D2E))) {
                    Icon(Icons.Filled.ShoppingCart, "أضف للسلة", Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun Shelf(title: String, list: List<Product>, open: (String) -> Unit, modifier: Modifier = Modifier, all: () -> Unit) {
    if (list.isEmpty()) return
    Column(modifier) {
    SectionTitle(title, all)
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list.take(10), key = { it.id }) { DealCard(it, open) }
    }
    }
}

@Composable
fun TodayOffers(open: (String) -> Unit, go: (String) -> Unit) = Column(Modifier.fillMaxWidth()) {
    // العروض لوحدها فوق، وتحتها أحدث المنتجات | فاصل | الأكثر مبيعاً
    val all = Store.products.filter(::inStore)
    Shelf(Config.t("offers", "عروض اليوم").trimStart { !it.isLetter() }, all.filter { it.sale < it.price }, open) { go("list/offers") }
    if (Config.shows("best")) Shelf(Config.t("best", "الأكثر مبيعاً").trimStart { !it.isLetter() },
        byDemand(all, popularity()), open) { go("list/best") }
}

@Composable
fun BestSellers(open: (String) -> Unit, go: (String) -> Unit) =
    Shelf(Config.t("best", "الأكثر مبيعاً").trimStart { !it.isLetter() }, byDemand(Store.products.filter(::inStore), popularity()), open) { go("all") }

@Composable
fun PromoCards(go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("promo1", "promo2").filter { Config.shows("${it}card") }.forEach { key ->
            val first = key == "promo1"
            val ink = if (first) Color.White else Color(0xFF0B3D2E)
            val image = Config.texts["${key}Image"].orEmpty()
            Card(Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(containerColor = if (first) Green else Sun)) {
                Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (image.isNotBlank()) AsyncImage(image, null, Modifier.fillMaxWidth().height(60.dp), contentScale = ContentScale.Fit)
                    else if (first) Icon(Icons.Filled.ShoppingCart, null, Modifier.size(36.dp), tint = ink)
                    else TruckIcon(ink)
                    Text(Config.t(key, if (first) "خصومات تصل إلى 70%" else "شحن سريع لباب البيت"), color = ink,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Button({ go(if (first) "all" else "all") }, colors = ButtonDefaults.buttonColors(
                        containerColor = if (first) Color.White else Green, contentColor = if (first) Green else Color.White)) {
                        Text(Config.t("${key}Button", if (first) "تسوق الآن ←" else "اعرف المزيد ←"), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun NewArrivals(open: (String) -> Unit, go: (String) -> Unit) {
    val list = Store.products.filter(::inStore).sortedByDescending { it.createdAt }.take(10)
    if (list.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Config.t("new", "وصل حديثاً").trimStart { !it.isLetter() }, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        TextButton({ go("all") }) { Text("عرض الكل ←") }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { p ->
            Card(Modifier.size(92.dp).clickable { open(p.id) }, shape = RoundedCornerShape(14.dp)) {
                ProductImage(p.image, p.name, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
fun LowerBanner(shop: () -> Unit) {
    var i by remember { mutableStateOf(0) }
    val list = Config.slides2
    if (list.isEmpty()) return
    LaunchedEffect(list.size) { while (list.size > 1) { kotlinx.coroutines.delay(3500); i = (i + 1) % list.size } }
    AsyncImage(list[i % list.size], null, Modifier.fillMaxWidth().padding(8.dp).aspectRatio(2.33f)
        .clip(RoundedCornerShape(20.dp)).clickable { shop() }, contentScale = ContentScale.Crop)
}

// تعديل شكل المتجر من لوحة المدير
@Composable
fun NewLookSettings(save: (Map<String, Any>) -> Unit) {
    Text("🎨 الواجهة الجديدة")
    listOf("subtitle" to "الجملة تحت الاسم", "heroTitle" to "عنوان البانر",
        "heroSub" to "السطر التاني في البانر", "bannerButton" to "زرار البانر", "offers" to "عنوان عروض اليوم",
        "best" to "عنوان الأكثر مبيعاً", "new" to "عنوان وصل حديثاً", "promo1" to "كلام الكارت اليمين", "promo1Button" to "زرار الكارت اليمين",
        "promo2" to "كلام الكارت الشمال", "promo2Button" to "زرار الكارت الشمال").forEach { (key, label) ->
        var v by remember(Config.texts[key]) { mutableStateOf(Config.texts[key].orEmpty()) }
        Field(v, label) { v = it }
        TextButton({ save(mapOf("texts" to mapOf(key to v.trim()))) }) { Text("حفظ $label") }
    }
    listOf("heroText" to "الكلام فوق صور البانر", "heroButton" to "زرار تسوق الآن",
        "promo1card" to "الكارت اليمين", "promo2card" to "الكارت الشمال").forEach { (key, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Switch(Config.shows(key), { on -> save(mapOf("hidden" to if (on) Config.hidden - key else Config.hidden + key)) })
        }
    }
}
// عنوان القسم وجنبه سهم بنفس شكل أيقونات القائمة اللي تحت
@Composable
fun SectionTitle(text: String, onClick: (() -> Unit)? = null) =
    Row(Modifier.clickable(enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (onClick != null) Icon(Icons.Filled.ArrowBack, "عرض $text", Modifier.padding(start = 4.dp).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurface)
    }