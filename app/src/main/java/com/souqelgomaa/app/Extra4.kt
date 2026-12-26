@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.firestore.DocumentSnapshot

// سعر ساعة الإعلان المدفوع (المدير بيغيره من تصميم المتجر)
fun hourPrice(): Int = Config.texts["hourPrice"]?.trim()?.toIntOrNull() ?: 10

val quickLists = listOf("offers" to "🔥 العروض", "new" to "⭐ وصل حديثاً", "best" to "🏆 الأكثر مبيعاً")

// الأقسام الرئيسية: بترتيب المدير، أو الأكثر طلباً
@Composable
fun sortedCategories(): List<Category> {
    val main = Store.categories.filter { it.parent.isEmpty() }
    if (Config.texts["catSort"] != "popular") return main
    val sold = popularity()
    return main.sortedByDescending { k ->
        val ids = Store.categories.filter { it.parent == k.id }.map { it.id } + k.id
        Store.products.filter { it.category in ids }.sumOf { sold[it.id] ?: 0.0 }
    }
}

private fun newest(list: List<Product>) = list.sortedByDescending { it.createdAt }

@Composable
fun QuickList(kind: String, open: (String) -> Unit) {
    val all = Store.products.filter(::inStore)
    val list = when (kind) {
        "offers" -> all.filter { it.sale < it.price }
        "new" -> newest(all)
        else -> byDemand(all, popularity())
    }
    Grid(list, open)
}

@Composable
private fun SmallShelf(title: String, list: List<Product>, open: (String) -> Unit) {
    if (list.isEmpty()) return
    Text(title, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list.take(10), key = { it.id }) { p ->
            Card(Modifier.width(104.dp).clickable { open(p.id) }, shape = RoundedCornerShape(14.dp)) {
                AsyncImage(p.image, p.name, Modifier.fillMaxWidth().height(76.dp).padding(4.dp), contentScale = ContentScale.Fit)
                Column(Modifier.padding(6.dp)) {
                    Text(p.name, maxLines = 1, fontSize = 11.sp)
                    Text("${p.sale} ج.م", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun NewAndBest(open: (String) -> Unit) {
    val all = Store.products.filter(::inStore)
    Column {
        if (Config.shows("new")) SmallShelf(Config.t("new", "⭐ وصل حديثاً"), newest(all), open)
        if (Config.shows("best")) SmallShelf(Config.t("best", "🔥 الأكثر مبيعاً"), byDemand(all, popularity()), open)
    }
}

// مربعين الإعلانات: مربع الأكل ومربع الأقسام
@Composable
fun AdTiles(open: (String) -> Unit, go: (String) -> Unit) {
    var ads by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").whereEqualTo("active", true)
            .addSnapshotListener { s, _ -> if (s != null) ads = s.documents }
        onDispose { l.remove() }
    }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30000); now = System.currentTimeMillis() } }
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("food", "🍽️ المطاعم", "food"), Triple("cats", "🗂️ الأقسام", "cats")).forEach { (slot, label, route) ->
            val ad = ads.firstOrNull {
                it.getString("slot") == slot && (it.getTimestamp("endAt")?.toDate()?.time ?: Long.MAX_VALUE) > now
            }
            Box(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(16.dp)).background(Green).clickable {
                val product = ad?.text("productId").orEmpty()
                if (product.isNotEmpty()) open(product) else go(route)
            }, Alignment.Center) {
                if (ad != null) AsyncImage(ad.text("image"), ad.text("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Text(ad?.text("title")?.ifEmpty { label } ?: label, Modifier.align(if (ad != null) Alignment.BottomCenter else Alignment.Center)
                    .padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    color = Color.White, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}
