package com.souqelgomaa.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot

// لوحة تحكم المدير في متجر تاجر واحد
@Composable
fun StoreControl(shop: DocumentSnapshot, products: List<DocumentSnapshot>, orders: List<DocumentSnapshot>,
                 accounts: () -> Unit, back: () -> Unit) {
    val c = LocalContext.current
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    var store by remember(shop.id) { mutableStateOf(shop.text("storeName")) }
    var phone by remember(shop.id) { mutableStateOf(shop.text("phone")) }
    val on = shop.text("status") == "approved"
    val mine = orders.filter { (it.get("merchantIds") as? List<*>).orEmpty().contains(shop.id) }
    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(back) { Text("⬅️ رجوع للتجار") }
        Text("🏪 ${shop.text("storeName").ifEmpty { shop.text("name") }}", fontSize = 22.sp)
        Big("💰 الحسابات", accounts)
        Row {
            Switch(on, { shop.reference.update("status", if (it) "approved" else "stopped").addOnFailureListener(::fail) })
            Text(if (on) "  المتجر شغال" else "  المتجر موقوف")
        }
        Field(store, "اسم المتجر") { store = it }
        Field(phone, "موبايل التواصل (مش بيغير رقم الدخول)") { phone = it }
        Big("💾 حفظ البيانات") {
            if (store.isBlank()) c.toast("اكتب اسم المتجر")
            else shop.reference.update("storeName", store.trim(), "phone", phone.trim())
                .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
        }
        if (shop.text("business").isEmpty()) {
            Text("قسم التاجر: ${shop.text("categoryName").ifEmpty { "لسه متحددش" }}")
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                Store.categories.forEach { k -> FilterChip(shop.text("categoryId") == k.id,
                    { shop.reference.update("categoryId", k.id, "categoryName", k.name).addOnFailureListener(::fail) }, { Text(k.name) }, Modifier.padding(2.dp)) }
            }
        }
        Text("الأوردرات: ${mine.size} | الجديدة: ${mine.count { it.text("status") == "pending" }}")
        Text("المنتجات (${products.size})", fontSize = 18.sp)
        ProductRows(products, editPrice = true)
    }
}

// قائمة المنتجات: المدير بيعدل السعر والكمية، والتاجر الكمية بس
@Composable
fun ProductRows(products: List<DocumentSnapshot>, editPrice: Boolean,
                request: (DocumentSnapshot, Map<String, Any>) -> Unit = { _, _ -> }) {
    val c = LocalContext.current
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        products.forEach { p ->
            key(p.id) {
                var price by remember { mutableStateOf(p.get("price")?.toString().orEmpty()) }
                var stock by remember { mutableStateOf(p.get("stock")?.toString().orEmpty()) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(p.text("name"))
                        if (editPrice) Field(price, "السعر") { price = it }
                        else Text("السعر: $price ج.م")
                        Field(stock, "الكمية") { stock = it }
                        if (editPrice) {
                            var friday by remember { mutableStateOf(p.get("fridayPrice")?.toString().orEmpty()) }
                            Field(friday, "سعر عرض الجمعة (فاضي = مفيش)") { friday = it }
                            androidx.compose.material3.TextButton({
                                p.reference.update("fridayPrice", friday.toDoubleOrNull() ?: 0.0).addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
                            }) { Text("حفظ عرض الجمعة") }
                        }
                        VariantStock(p, if (editPrice) null else ({ text -> request(p, mapOf("variantStock" to text)) }))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({
                                val newPrice = price.toDoubleOrNull()
                                val newStock = stock.toIntOrNull()
                                if (newPrice == null || newStock == null) c.toast("اكتب أرقام صحيحة")
                                else (if (editPrice) p.reference.update("price", newPrice, "stock", newStock) else null)?.addOnSuccessListener { c.toast("اتحفظ") }?.addOnFailureListener(::fail)
                                if (!editPrice && newPrice != null && newStock != null) request(p, mapOf("stock" to newStock))
                            }) { Text(if (editPrice) "حفظ" else "إرسال للمدير") }
                            if (editPrice) ConfirmButton("🗑️ حذف", "تحذف ${p.text("name")}؟") { p.reference.delete().addOnFailureListener(::fail) }
                        }
                    }
                }
            }
        }
    }
}
