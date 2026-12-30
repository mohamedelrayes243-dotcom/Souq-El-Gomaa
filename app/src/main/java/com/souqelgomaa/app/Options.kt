package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

fun isFriday() = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY

fun options(p: Product, key: String) = p.extra[key].orEmpty().split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
fun needsOptions(p: Product) = options(p, "colors").isNotEmpty() || options(p, "clothSizes").isNotEmpty()

// null يعني العميل لسه ماختارش
fun withOptions(chosen: Product, p: Product, color: String, size: String): Product? {
    if (options(p, "colors").isNotEmpty() && color.isEmpty()) return null
    if (options(p, "clothSizes").isNotEmpty() && size.isEmpty()) return null
    val picked = listOf(color, size).filter { it.isNotEmpty() }.joinToString(" / ")
    return if (picked.isEmpty()) chosen else chosen.copy(id = "${chosen.id}@$picked")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptionChips(title: String, list: List<String>, selected: String, pick: (String) -> Unit) {
    if (list.isEmpty()) return
    Text("$title: $selected")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { FilterChip(selected == it, { Haptic.tap(); pick(it) }, { Text(it) }) }
    }
}

// التاجر يطلب سعر لعروض الجمعة والمدير يوافق
@Composable
fun FridayForm(products: List<com.google.firebase.firestore.DocumentSnapshot>, send: (String, String, Double) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🔥 عروض يوم الجمعة")
        products.forEach { p ->
            key(p.id) {
                var price by remember { mutableStateOf("") }
                Text("${p.text("name")} — السعر الحالي ${p.get("price")}")
                Field(price, "سعر الجمعة") { price = it }
                Button({ price.toDoubleOrNull()?.takeIf { it > 0 }?.let { send(p.id, p.text("name"), it); price = "" } }) { Text("إرسال للمدير") }
            }
        }
    }

fun combos(colors: List<String>, sizes: List<String>): List<String> = when {
    colors.isEmpty() -> sizes
    sizes.isEmpty() -> colors
    else -> colors.flatMap { c -> sizes.map { "$c / $it" } }
}

// كمية الاختيار، وnull لو التاجر لسه ماحددهاش
fun variantLeft(p: Product, key: String): Int? = p.extra["variantStock"].orEmpty().split(";")
    .firstOrNull { it.substringBeforeLast("=") == key }?.substringAfterLast("=")?.toIntOrNull()

@Composable
fun VariantStock(p: com.google.firebase.firestore.DocumentSnapshot) {
    fun split(k: String) = p.get(k)?.toString().orEmpty().split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
    val all = combos(split("colors"), split("clothSizes"))
    if (all.isEmpty()) return
    val saved = p.get("variantStock")?.toString().orEmpty().split(";").associate { it.substringBeforeLast("=") to it.substringAfterLast("=", "") }
    val values = remember(p.id) { mutableStateMapOf<String, String>().apply { all.forEach { put(it, saved[it].orEmpty()) } } }
    val c = androidx.compose.ui.platform.LocalContext.current
    Text("مخزون كل لون / مقاس")
    all.forEach { key -> Field(values[key].orEmpty(), key) { values[key] = it } }
    Button({
        val text = all.mapNotNull { k -> values[k]?.toIntOrNull()?.let { "$k=$it" } }.joinToString(";")
        p.reference.update("variantStock", text).addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener { c.toast("تعذر الحفظ") }
    }) { Text("حفظ مخزون الاختيارات") }
}
