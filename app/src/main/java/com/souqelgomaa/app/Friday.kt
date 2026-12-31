package com.souqelgomaa.app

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
    val groups = Store.products.filter(::inStore).filter { friday(it) > 0 }
        .groupBy { it.extra["fridaySection"].orEmpty().ifBlank { "عروض الجمعة" } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("🔥 " + Config.t("fridayTitle", "عروض الجمعة"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(if (isFriday()) "العروض شغالة النهارده" else "أسعار العروض بتتفعل يوم الجمعة")
        }
        if (groups.isEmpty()) item { Text("لسه مفيش عروض") }
        groups.forEach { (section, list) ->
            item { Text(section, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Green) }
            items(list.chunked(3)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        Card(Modifier.weight(1f).clickable { open(p.id) }, shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ProductImage(p.image, p.name, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
                                Text(p.name, fontSize = 12.sp, maxLines = 1)
                                Text("${friday(p)} ج.م", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Green, maxLines = 1)
                                Text("بدل ${p.price}", fontSize = 10.sp, maxLines = 1)
                                CartButton(p)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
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
