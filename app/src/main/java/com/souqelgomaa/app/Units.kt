package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions

fun amount(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

fun readSizes(value: Any?): List<Pair<Double, Double>> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull {
    val q = it["qty"]?.toString()?.toDoubleOrNull()
    val price = it["price"]?.toString()?.toDoubleOrNull()
    if (q != null && price != null && q > 0 && price > 0) q to price else null
}

// رقم 0 = وحدة واحدة بالسعر الأساسي، والباقي الأحجام الإضافية بنفس نسبة الخصم
fun sized(p: Product, i: Int): Product? {
    val (q, price) = if (i == 0) 1.0 to p.price else p.sizes.getOrNull(i - 1) ?: return null
    val ratio = if (p.price > 0) p.sale / p.price else 1.0
    return p.copy(id = "${p.id}#$i", name = "${p.name} (${amount(q)} ${p.unit})", price = price,
        sale = Math.round(price * ratio * 100) / 100.0)
}

fun sizesData(rows: List<Pair<String, String>>) = rows.mapNotNull { (q, price) ->
    val a = q.toDoubleOrNull()
    val b = price.toDoubleOrNull()
    if (a != null && b != null && a > 0 && b > 0) mapOf("qty" to a, "price" to b) else null
}

@Composable
fun UnitFields(unit: String, pickUnit: (String) -> Unit, rows: List<Pair<String, String>>, change: (List<Pair<String, String>>) -> Unit) {
    Text("البيع بـ (السعر الأساسي لوحدة واحدة)")
    Row {
        listOf("قطعة", "كيلو", "لتر").forEach { u -> FilterChip(unit == u, { pickUnit(u) }, { Text(u) }, Modifier.padding(3.dp)) }
    }
    rows.forEachIndexed { i, row ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(row.first, { v -> change(rows.toMutableList().also { it[i] = v to row.second }) },
                Modifier.weight(1f), singleLine = true, label = { Text("الكمية ($unit)") })
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(row.second, { v -> change(rows.toMutableList().also { it[i] = row.first to v }) },
                Modifier.weight(1f), singleLine = true, label = { Text("سعرها") })
            TextButton({ change(rows.filterIndexed { n, _ -> n != i }) }) { Text("✕") }
        }
    }
    TextButton({ change(rows + ("" to "")) }) { Text("➕ كمية تانية بسعر (مثلاً 0.5)") }
}

// المدير بيحدّث عدد مرات طلب كل منتج، علشان الرئيسية تعرض الأكثر طلبًا
fun savePopular(orders: List<DocumentSnapshot>) {
    val sold = mutableMapOf<String, Double>()
    orders.filter { it.text("status") !in listOf("cancelled", "failed", "returned") }.forEach { o ->
        (o.get("items") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().forEach {
            val id = it["id"]?.toString().orEmpty().substringBefore("#")
            if (id.isNotEmpty()) sold[id] = (sold[id] ?: 0.0) + (it["qty"]?.toString()?.toDoubleOrNull() ?: 1.0)
        }
    }
    if (sold.isNotEmpty()) db.collection("settings").document("popular")
        .set(mapOf("sold" to sold), SetOptions.mergeFields("sold"))
}