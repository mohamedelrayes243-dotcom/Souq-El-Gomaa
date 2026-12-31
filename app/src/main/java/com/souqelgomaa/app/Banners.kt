package com.souqelgomaa.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.firestore.*

// بيتملى من الشاشة الرئيسية عشان الشارات والبنرات تفتح صفحاتها
object TagPage { var go: (String) -> Unit = {} }

@Composable
private fun bannersDoc(store: FirebaseFirestore) = liveDocs("banners") {
    store.collection("settings").whereEqualTo(FieldPath.documentId(), "banners")
}.firstOrNull()

@Composable
fun OfferStrip(go: (String) -> Unit) {
    val d = bannersDoc(db) ?: return
    val shown = (1..10).filter { d.text("image$it").isNotEmpty() }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { n ->
            AsyncImage(d.text("image$n"), d.text("title$n"), Modifier.width(220.dp).height(320.dp).clip(RoundedCornerShape(18.dp))
                .clickable { Haptic.tap(); go("offer/$n") }, contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun OfferPage(n: String, open: (String) -> Unit) {
    val d = bannersDoc(db)
    ProductList(Store.products.filter { it.extra["offerPage"] == n }, open, header = {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val head = d?.text("header$n").orEmpty().ifEmpty { d?.text("image$n").orEmpty() }
            if (head.isNotEmpty()) AsyncImage(head, null, Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop)
            Text(d?.text("title$n").orEmpty(), fontSize = 22.sp)
        }
    })
}

@Composable
fun BannersAdmin(store: FirebaseFirestore, products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    var n by remember { mutableStateOf(1) }
    var target by remember { mutableStateOf("") }
    var picture by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var sale by remember { mutableStateOf("") }
    val d = bannersDoc(store)
    var title by remember(n, d?.text("title$n")) { mutableStateOf(d?.text("title$n").orEmpty()) }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    fun save(key: String, value: String) {
        store.collection("settings").document("banners").set(mapOf("$key$n" to value), SetOptions.merge())
            .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching { imageData(c, uri) }.onSuccess { if (target == "product") picture = it else save(target, it) }
            .onFailure { c.toast("تعذر قراءة الصورة") }
    }
    fun choose(what: String) { target = what; pick.launch("image/*") }
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            (1..10).forEach { k -> FilterChip(n == k, { n = k }, { Text("بنر $k") }, Modifier.padding(2.dp)) }
        }
        Field(title, "اسم صفحة العرض") { title = it }
        Big("💾 حفظ الاسم") { save("title", title.trim()) }
        Big("🖼️ صورة البنر الطولي") { choose("image") }
        Big("🖼️ صورة أعلى الصفحة") { choose("header") }
        d?.text("image$n")?.takeIf { it.isNotEmpty() }?.let {
            AsyncImage(it, null, Modifier.height(160.dp))
            TextButton({ save("image", "") }) { Text("🗑️ إخفاء البنر") }
        }
        Text("➕ منتج جديد في الصفحة", fontSize = 18.sp)
        Field(name, "اسم المنتج") { name = it }
        Field(price, "السعر قبل الخصم") { price = it }
        Field(sale, "السعر بعد الخصم") { sale = it }
        Big(if (picture.isEmpty()) "📷 صورة المنتج" else "✅ الصورة جاهزة") { choose("product") }
        Big("إضافة المنتج") {
            val before = price.toDoubleOrNull()
            val after = sale.toDoubleOrNull()
            if (name.isBlank() || picture.isEmpty() || before == null || after == null || after <= 0 || after > before) c.toast("راجع الاسم والصورة والسعرين")
            else store.collection("products").add(mapOf("name" to name.trim(), "price" to before, "offerPrice" to after,
                "offerPage" to "$n", "imageUrl" to picture, "stock" to 100, "categoryId" to "", "categoryName" to title,
                "description" to "", "createdAt" to FieldValue.serverTimestamp()))
                .addOnSuccessListener { name = ""; price = ""; sale = ""; picture = ""; c.toast("اتضاف (الكمية 100)") }.addOnFailureListener(::fail)
        }
        Text("منتجات موجودة: اكتب سعر العرض وضيفها", fontSize = 18.sp)
        products.forEach { p ->
            key(p.id, n) {
                val inside = p.text("offerPage") == "$n"
                var offer by remember { mutableStateOf("") }
                Text("${p.text("name")} — ${p.text("price")}" + if (inside) " ← ${p.text("offerPrice")} ✅" else "")
                if (inside) TextButton({ p.reference.update("offerPage", "", "offerPrice", 0).addOnFailureListener(::fail) }) { Text("شيله من الصفحة") }
                else Row {
                    OutlinedTextField(offer, { offer = it }, Modifier.weight(1f), singleLine = true, label = { Text("سعر العرض") })
                    TextButton({
                        val v = offer.toDoubleOrNull()
                        if (v == null || v <= 0) c.toast("اكتب سعر صحيح")
                        else p.reference.update("offerPage", "$n", "offerPrice", v).addOnFailureListener(::fail)
                    }) { Text("إضافة") }
                }
            }
        }
    }
}

@Composable
fun TagsAdmin(products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        products.forEach { p ->
            Text(p.text("name"))
            Row {
                listOf("isNew" to "وصل حديثاً", "isBest" to "الأكثر مبيعاً").forEach { (field, label) ->
                    val on = p.getBoolean(field) == true
                    FilterChip(on, { p.reference.update(field, !on).addOnFailureListener { c.toast("تعذر الحفظ") } }, { Text(label) }, Modifier.padding(2.dp))
                }
            }
        }
    }
}
