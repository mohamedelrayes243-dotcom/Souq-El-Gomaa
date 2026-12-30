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
fun VariantStock(p: com.google.firebase.firestore.DocumentSnapshot, send: ((String) -> Unit)?) {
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
        if (send != null) send(text) else p.reference.update("variantStock", text).addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener { c.toast("تعذر الحفظ") }
    }) { Text(if (send == null) "حفظ مخزون الاختيارات" else "إرسال المخزون للمدير") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Picker(title: String, preset: List<String>, picked: List<String>, change: (List<String>) -> Unit) {
    var other by remember { mutableStateOf("") }
    Text(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (preset + picked).distinct().forEach { v ->
            FilterChip(v in picked, { change(if (v in picked) picked - v else picked + v) }, { Text(v) })
        }
    }
    Field(other, "إضافة غير الموجود") { other = it }
    TextButton({
        val v = other.filter { it !in ",،;=/" }.trim()
        if (v.isNotEmpty()) { change((picked + v).distinct()); other = "" }
    }) { Text("➕ إضافة") }
}

// الألوان والمقاسات وكمية كل اختيار في مكان واحد
@Composable
fun VariantPicker(colors: String, sizes: String, stock: Map<String, String>,
                  change: (String, String, Map<String, String>) -> Unit) {
    val c = colors.split(",").filter { it.isNotEmpty() }
    val s = sizes.split(",").filter { it.isNotEmpty() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Picker("🎨 الألوان", listOf("أسود", "أبيض", "رمادي", "أحمر", "أزرق", "كحلي", "أخضر", "بيج", "بني", "بينك"), c) {
                change(it.joinToString(","), sizes, stock) }
            Picker("📏 المقاسات", listOf("S", "M", "L", "XL", "XXL", "XXXL") + (36..45).map { "$it" }, s) {
                change(colors, it.joinToString(","), stock) }
            combos(c, s).forEach { k -> Field(stock[k].orEmpty(), "كمية $k") { change(colors, sizes, stock + (k to it)) } }
        }
    }
}
