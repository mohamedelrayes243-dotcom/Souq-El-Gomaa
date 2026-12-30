package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*

// توحيد الحروف العربي عشان البحث يلاقي (أ/ا ، ة/ه ، ى/ي ، الأرقام العربي)
fun norm(s: String): String = s.trim().lowercase()
    .replace(Regex("[\u064B-\u0652\u0640]"), "")
    .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
    .map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

fun matches(q: String, vararg fields: String): Boolean {
    val text = norm(fields.joinToString(" "))
    return norm(q).split(" ").all { it in text }
}

fun productMatches(q: String, p: Product) = matches(q, p.name, p.description, p.extra["brand"].orEmpty(),
    p.extra["categoryName"].orEmpty(), Store.categories.find { it.id == p.category }?.name.orEmpty())

// أي منتج ليه قسم يظهر في المتجر حتى لو تبع مطعم
fun inStore(p: Product) = p.category.isNotEmpty() || p.extra["restaurantId"].isNullOrEmpty()

// عدد مرات طلب كل منتج
@Composable
fun popularity(): Map<String, Double> {
    var sold by remember { mutableStateOf(mapOf<String, Double>()) }
    androidx.compose.runtime.SideEffect {
        if (sold.isNotEmpty()) Top.ids = sold.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(6).map { it.key }.toSet()
    }
    DisposableEffect(Unit) {
        val l = db.collection("settings").document("popular").addSnapshotListener { s, _ ->
            sold = (s?.get("sold") as? Map<*, *>)?.entries?.associate { "${it.key}" to (it.value.toString().toDoubleOrNull() ?: 0.0) }.orEmpty()
        }
        onDispose { l.remove() }
    }
    return sold
}

// الأكثر طلبًا، ثم التقييم، ثم الأحدث
fun byDemand(list: List<Product>, sold: Map<String, Double>) = list.sortedWith(
    compareByDescending<Product> { sold[it.id] ?: 0.0 }
        .thenByDescending { it.extra["rating"]?.toDoubleOrNull() ?: 0.0 }
        .thenByDescending { it.createdAt })

// قائمة منتجات فيها بحث وترتيب
@Composable
fun ProductList(products: List<Product>, open: (String) -> Unit, header: (@Composable () -> Unit)? = null,
                search: Boolean = true, compact: Boolean = false, footer: (@Composable () -> Unit)? = null) {
    var q by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SORTS[0]) }
    var offers by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(false) }
    val base = byDemand(products, popularity()).filter { productMatches(q, it) && (!offers || it.sale < it.price) &&
        (category.isEmpty() || it.category == category) }
    val shown = when (sort) {
        SORTS[1] -> base.sortedBy { it.sale }
        SORTS[2] -> base.sortedByDescending { it.sale }
        SORTS[3] -> base.sortedByDescending { it.createdAt }
        else -> base
    }
    if (filters) FilterSheet(sort, offers, category, { s, o, k -> sort = s; offers = o; category = k }) { filters = false }
    Column {
        if (search) {
            SouqSearch(q) { q = it }
            androidx.compose.material3.TextButton({ Haptic.tap(); filters = true }) { androidx.compose.material3.Text("⚙️ فلترة وترتيب") }
        }
        // وقت البحث بنخفي الإعلانات عشان النتايج تظهر على طول
        Grid(shown, open, if (q.isBlank()) header else null, if (q.isBlank()) footer else null, compact)
    }
}