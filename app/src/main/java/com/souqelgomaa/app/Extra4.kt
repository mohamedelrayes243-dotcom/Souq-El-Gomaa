@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.material3.MaterialTheme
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
    // المطاعم والسوبر ماركت ليهم مربعات لوحدهم فوق
    val main = Store.categories.filter { k -> k.parent.isEmpty() && listOf("مطاعم", "المطاعم", "سوبر ماركت", "السوبر ماركت").none { it == k.name.trim() } }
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

// وصل حديثاً والأكثر مبيعاً بنفس كارت عروض اليوم
@Composable
fun NewAndBest(open: (String) -> Unit, go: (String) -> Unit) {
    val all = Store.products.filter(::inStore)
    Column {
        if (Config.shows("new") && !Config.shows("offers")) Shelf(Config.t("new", "وصل حديثاً").trimStart { !it.isLetter() }, newest(all), open) { go("list/new") }
        if (Config.shows("best")) Shelf(Config.t("best", "الأكثر مبيعاً").trimStart { !it.isLetter() }, byDemand(all, popularity()), open) { go("list/best") }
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
        listOf(Triple("cats", "الأقسام", "cats"), Triple("market", "سوبر ماركت", "market"), Triple("food", "المطاعم", "food")).filter { Config.shows("tile:ad_${it.first}") }.forEach { (slot, label, route) ->
            val ad = ads.firstOrNull {
                it.getString("slot") == slot && (it.getTimestamp("endAt")?.toDate()?.time ?: Long.MAX_VALUE) > now
            }
            Card(Modifier.weight(1f).height(112.dp).clickable {
                val product = ad?.text("productId").orEmpty()
                if (product.isNotEmpty()) open(product) else go(route)
            }, shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(3.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
              Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                val picture = ad?.text("image")?.takeIf { it.isNotEmpty() }
                    ?: Config.texts["tileImage:ad_$slot"].orEmpty().ifEmpty { asset(slot) }
                AsyncImage(picture, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
                Text(Config.texts["tileLabel:$slot"].orEmpty().ifEmpty { label }, Modifier.padding(8.dp), color = Color.White, fontSize = 15.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
              }
            }
        }
    }
}