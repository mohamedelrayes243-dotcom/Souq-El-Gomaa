package com.souqelgomaa.app

import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot

private fun friday(p: Product) = p.extra["fridayPrice"]?.toDoubleOrNull() ?: 0.0

@Composable
fun FridayPage(open: (String) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val groups = Store.products.filter(::inStore).filter { friday(it) > 0 }
        .groupBy { it.extra["fridaySection"].orEmpty().ifBlank { "عروض الجمعة" } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { FridayBanner { all = true } }
        item { Text(if (isFriday()) "العروض شغالة النهارده" else "أسعار العروض بتتفعل يوم الجمعة", fontSize = 12.sp) }
        if (groups.isEmpty()) item { Text("لسه مفيش عروض") }
        groups.forEach { (section, list) ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔥 $section", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (list.size > 6) TextButton({ all = !all }) { Text(if (all) "عرض أقل" else "عرض الكل") }
                }
            }
            items((if (all) list else list.take(6)).chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { FridayCard(it, open, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FridayBanner(shop: () -> Unit) {
    val picture = Config.texts["fridayImage"].orEmpty()
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF111111), Color(0xFF4A4A4A))))) {
        if (picture.isNotEmpty()) AsyncImage(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🔥 " + Config.t("fridayTitle", "عروض الجمعة البيضاء"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(Config.t("fridayText", "عروض حصرية ليوم الجمعة"), color = Color.White, fontSize = 12.sp)
                Text(Config.t("fridayButton", "تسوق الآن"), Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEDEDED))
                    .clickable { Haptic.tap(); shop() }.padding(horizontal = 18.dp, vertical = 7.dp), color = Color.Black, fontSize = 13.sp)
            }
            if (picture.isEmpty()) Text("🛍️🎁", fontSize = 40.sp)
        }
    }
}

@Composable
private fun FridayCard(p: Product, open: (String) -> Unit, modifier: Modifier) =
    Card(modifier.pressScale().clickable { open(p.id) }, shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFE3E3E3)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box {
                ProductImage(p.image, p.name, Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(12.dp)))
                val price = friday(p)
                if (price < p.price && p.price > 0) Text("خصم ${Math.round((1 - price / p.price) * 100)}%",
                    Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp)).background(Color(0xFFFFCA28)).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.align(Alignment.TopStart).size(34.dp).clip(CircleShape).background(Color(0xFF111111))
                    .clickable { Store.fav(p.id) }, Alignment.Center) {
                    Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة",
                        Modifier.size(19.dp), tint = if (p.id in Store.favs) Color(0xFFE53935) else Color.White)
                }
            }
            Text(p.name, fontSize = 13.sp, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                Text("${friday(p)} ج.م", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("${p.price}", fontSize = 11.sp, color = Color.Gray, textDecoration = TextDecoration.LineThrough, maxLines = 1)
            }
            Button({ addToCart(p) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), contentPadding = PaddingValues(4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111111), contentColor = Color.White)) {
                Icon(Icons.Filled.ShoppingCart, null, Modifier.size(16.dp)); Text("  أضف للسلة", fontSize = 12.sp)
            }
        }
    }

@Composable
fun FridayAdmin(products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    var search by remember { mutableStateOf("") }
    val active = products.count { (it.get("fridayPrice")?.toString()?.toDoubleOrNull() ?: 0.0) > 0 }
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("منتجات في عروض الجمعة: $active", fontSize = 18.sp)
        Field(search, "بحث بالاسم") { search = it }
        products.filter { it.text("name").contains(search.trim(), true) }
            .sortedByDescending { it.get("fridayPrice")?.toString()?.toDoubleOrNull() ?: 0.0 }.take(40).forEach { p ->
            key(p.id) {
                var price by remember { mutableStateOf(p.get("fridayPrice")?.toString()?.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 }.orEmpty()) }
                var section by remember { mutableStateOf(p.text("fridaySection")) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${p.text("name")} — السعر ${p.get("price")}")
                        Field(price, "سعر الجمعة") { price = it }
                        Field(section, "اسم القسم في الصفحة (اختياري)") { section = it }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({
                                val v = price.map { if (it.isDigit()) Character.digit(it, 10).toString() else if (it == '٫') "." else it.toString() }
                                    .joinToString("").toDoubleOrNull()
                                if (v == null || v <= 0) c.toast("اكتب سعر صحيح")
                                else p.reference.update("fridayPrice", v, "fridaySection", section.trim())
                                    .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener { c.toast("تعذر الحفظ") }
                            }) { Text("حفظ") }
                            TextButton({ price = ""; p.reference.update("fridayPrice", 0).addOnFailureListener { c.toast("تعذر الحذف") } }) { Text("شيله من العروض") }
                        }
                    }
                }
            }
        }
    }
}
