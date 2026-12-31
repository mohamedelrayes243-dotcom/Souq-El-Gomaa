package com.souqelgomaa.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore

private val CANCELLED = listOf("cancelled", "failed", "returned")

// بيشتغل من لوحة المدير (عنده صلاحية): يخصم كمية الأوردرات الجديدة ويرجّع كمية الملغي
@Composable
fun StockSync(store: FirebaseFirestore, orders: List<DocumentSnapshot>) {
    val c = LocalContext.current
    LaunchedEffect(orders) {
        orders.forEach { o ->
            val off = o.text("status") in CANCELLED
            if (o.getBoolean("needsStock") == true || (off && o.getBoolean("stockTaken") == true))
                moveStock(store, o) { c.toast("تعذر تحديث المخزون: ${it.message}") }
        }
    }
}

// Transaction عشان الخصم يحصل مرة واحدة حتى لو أكتر من جهاز فاتح اللوحة
private fun moveStock(store: FirebaseFirestore, order: DocumentSnapshot, fail: (Exception) -> Unit) {
    store.runTransaction { tx ->
        val o = tx.get(order.reference)
        val off = o.getString("status") in CANCELLED
        val take = o.getBoolean("needsStock") == true && !off
        val back = off && o.getBoolean("stockTaken") == true
        if (take || back) {
            val sign = if (take) -1 else 1
            val items = (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
                .filter { !it["id"]?.toString().isNullOrBlank() }
            // كل القراءات لازم تبقى قبل أي كتابة
            val products = items.map { it["id"].toString() }.distinct()
                .map { tx.get(store.collection("products").document(it)) }.filter { it.exists() }
            products.forEach { p ->
                val mine = items.filter { it["id"].toString() == p.id }
                fun qty(list: List<Map<*, *>>) = list.sumOf { it["qty"]?.toString()?.toIntOrNull() ?: 1 }
                val changes = mutableMapOf<String, Any>()
                p.get("stock")?.toString()?.toDoubleOrNull()?.let {
                    changes["stock"] = maxOf(0, it.toInt() + sign * qty(mine))
                }
                val variants = p.getString("variantStock").orEmpty()
                if (variants.isNotEmpty()) changes["variantStock"] = variants.split(";").joinToString(";") { part ->
                    val key = part.substringBeforeLast("=")
                    val left = part.substringAfterLast("=").toIntOrNull() ?: 0
                    "$key=${maxOf(0, left + sign * qty(mine.filter { it["variant"] == key }))}"
                }
                if (changes.isNotEmpty()) tx.update(p.reference, changes)
            }
            tx.update(order.reference, mapOf("needsStock" to false, "stockTaken" to take))
        } else if (off) tx.update(order.reference, "needsStock", false)
        null
    }.addOnFailureListener(fail)
}
