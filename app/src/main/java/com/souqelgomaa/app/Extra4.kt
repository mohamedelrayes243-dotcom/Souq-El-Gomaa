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
        listOf(Triple("food", "المطاعم", "food"), Triple("market", "سوبر ماركت", "market"), Triple("cats", "الأقسام", "cats")).filter { Config.shows("tile:ad_${it.first}") }.forEach { (slot, label, route) ->
            val ad = ads.firstOrNull {
                it.getString("slot") == slot && (it.getTimestamp("endAt")?.toDate()?.time ?: Long.MAX_VALUE) > now
            }
            Box(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(16.dp)).background(Green).clickable {
                val product = ad?.text("productId").orEmpty()
                if (product.isNotEmpty()) open(product) else go(route)
            }, Alignment.Center) {
                val picture = ad?.text("image") ?: Config.texts["tileImage:ad_$slot"].orEmpty()
                if (picture.isNotEmpty()) AsyncImage(picture, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Text(Config.texts["tileLabel:$slot"].orEmpty().ifEmpty { label }, Modifier.align(if (picture.isNotEmpty()) Alignment.BottomCenter else Alignment.Center)
                    .padding(5.dp).clip(RoundedCornerShape(50)).background(Config.texts["tileColor"]?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: Green).padding(horizontal = 8.dp, vertical = 4.dp),
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
fun ProductsBanner() = Column(Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(20.dp)).background(Green).padding(18.dp),
    horizontalAlignment = Alignment.CenterHorizontally) {
    Text("سوق الجمعة", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    Text("أفضل الخصومات", Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Sun).padding(horizontal = 16.dp, vertical = 4.dp),
        color = Color(0xFF0B3D2E), fontSize = 15.sp, fontWeight = FontWeight.Bold)
}