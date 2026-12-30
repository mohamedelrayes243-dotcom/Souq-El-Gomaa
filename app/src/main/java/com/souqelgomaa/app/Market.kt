@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val MARKET_SECTIONS = listOf("بقالة", "ألبان وجبن", "مشروبات", "خضار وفاكهة", "لحوم ودواجن", "مجمدات", "مخبوزات",
    "حلويات وسناكس", "زيوت وسمن", "أرز ومكرونة", "معلبات", "شاي وقهوة", "منظفات", "عناية شخصية", "مستلزمات أطفال", "أدوات منزلية", "أخرى")

@Composable
fun MarketScreen(open: (String) -> Unit, food: Boolean = false) {
    val kind = if (food) "مطعم" else "سوبر ماركت"
    val markets = liveDocs(if (food) "foods" else "markets") { db.collection("restaurants").whereEqualTo("active", true) }.filter { (it.text("type") == "market") != food }
    var chosen by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf("") }
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    val current = markets.find { it.id == chosen }
    if (current == null) LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            val key = if (food) "food" else "market"
            fun t(part: String, other: String) = Config.texts["${key}Banner$part"].orEmpty().ifEmpty { other }
            val picture = t("Image", "")
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0B4A36))) {
                if (picture.isNotEmpty()) AsyncImage(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = if (picture.isEmpty()) 0f else 0.35f)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Title", if (food) "أكلك المفضل" else "طلبات البيت"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(t("Text", if (food) "اطلب من مطاعم منطقتك" else "من السوبر ماركت لحد بابك"), color = Color.White, fontSize = 12.sp)
                    }
                    Tag(t("Button", "توصيل للبيت"), Sun, Color(0xFF0B3D2E), Modifier)
                }
            }
        }
        item(span = { GridItemSpan(2) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("الكل", "مفتوح الآن", "توصيل سريع").forEachIndexed { n, l ->
                    androidx.compose.material3.FilterChip(filter == n, { filter = n }, { Text(l) })
                }
            }
        }
        item(span = { GridItemSpan(2) }) {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("ابحث عن $kind أو منتج...") }, leadingIcon = { Icon(Icons.Filled.Search, null) })
                Text(Config.t(if (food) "foodTitle" else "marketTitle", "اختار ال$kind"), Modifier.padding(top = 14.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Green)
                Text(if (markets.isEmpty()) "لسه مفيش $kind" else "تصفح المتاجر المتاحة")
            }
        }
        items(markets.filter { filter == 0 || (filter == 1 && it.getBoolean("open") != false && Shops.openNow(it.id) != false) || (filter == 2 && it.getBoolean("fast") == true) }.filter { m -> matches(q, m.text("name"), m.text("address")) ||
            Store.products.any { it.extra["restaurantId"] == m.id && productMatches(q, it) } }, key = { it.id }) { m ->
            Card(Modifier.clickable { chosen = m.id; section = "" }, shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                val tint = listOf(0xFFFFE3C2, 0xFFFFD8D2, 0xFFFFF0B8, 0xFFDCEFF5)[(m.id.hashCode() and 0x7fffffff) % 4]
                Box(Modifier.fillMaxWidth().height(140.dp).background(Color(tint))) {
                    if (m.text("image").isNotEmpty()) AsyncImage(m.text("image"), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text(if (food) "🍴" else "🛒", Modifier.align(Alignment.Center), fontSize = 52.sp, color = Green)
                    val open_ = m.getBoolean("open") != false && Shops.openNow(m.id) != false
                    Tag(if (open_) "مفتوح" else "مغلق", if (open_) Green else Color.Gray, Color.White, Modifier.align(Alignment.TopStart))
                    if (m.text("stars").isNotEmpty()) Tag("★ ${m.text("stars")}", Color.White, Color.Black, Modifier.align(Alignment.TopEnd))
                    if (m.getBoolean("fast") == true) Tag("توصيل سريع", Sun, Color(0xFF0B3D2E), Modifier.align(Alignment.BottomStart))
                }
                Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(m.text("name"), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("📍 ${m.text("address")}", fontSize = 12.sp, maxLines = 1)
                    Shops.range(m.id)?.let { Text(it, fontSize = 12.sp, maxLines = 1) }
                    Text(listOfNotNull(m.text("time").takeIf { it.isNotEmpty() }?.let { "⏱ $it دقيقة" },
                        null).joinToString(" • "), fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        val promo = Config.texts["marketBanner"].orEmpty()
        if (!food && promo.isNotEmpty()) item(span = { GridItemSpan(2) }) {
            Text(promo, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Sun).padding(16.dp),
                color = Color(0xFF0B3D2E), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        val items = Store.products.filter { it.extra["restaurantId"] == current.id }
        Column {
            TextButton({ chosen = "" }) { Text("➡️ ${current.text("name")}") }
            if (!food) SheetPicker("القسم", MARKET_SECTIONS.toList(), section) { section = it }
            key(current.id, section) { ProductList(items.filter { section.isEmpty() || it.extra["section"] == section }, open, compact = true) }
        }
    }
}

@Composable
private fun Tag(text: String, back: Color, ink: Color, modifier: Modifier) =
    Text(text, modifier.padding(6.dp).clip(RoundedCornerShape(8.dp)).background(back).padding(horizontal = 6.dp, vertical = 2.dp),
        color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)