@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.souqelgomaa.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private fun money(v: Double) = "%.2f".format(v)
private fun month(d: DocumentSnapshot) = d.getTimestamp("createdAt")?.toDate()
    ?.let { java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(it) }.orEmpty()
private fun items(o: DocumentSnapshot, id: String) = (o.get("items") as? List<*>).orEmpty()
    .filterIsInstance<Map<*, *>>().filter { it["merchantId"] == id }
private fun n(v: Any?) = v?.toString()?.toDoubleOrNull()

// المبيعات والعمولة لمتجر في أوردر واحد
private fun amounts(o: DocumentSnapshot, id: String, current: Double): Pair<Double, Double> {
    val base = n((o.get("rates") as? Map<*, *>)?.get(id)) ?: current
    var sales = 0.0
    var fee = 0.0
    items(o, id).forEach {
        val line = (n(it["price"]) ?: 0.0) * (n(it["qty"]) ?: 0.0)
        sales += line
        fee += line * (n(it["offerRate"]) ?: base) / 100
    }
    return sales to fee
}

@Composable
private fun MonthPicker(docs: List<DocumentSnapshot>, selected: String, pick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        (listOf("") + docs.map(::month).filter { it.isNotEmpty() }.distinct().sortedDescending()).forEach { m ->
            FilterChip(selected == m, { pick(m) }, { Text(m.ifEmpty { "الكل" }) }, Modifier.padding(2.dp))
        }
    }
}

@Composable
private fun StoreAccount(name: String, id: String, rate: Double, delivered: List<DocumentSnapshot>,
                         paid: List<DocumentSnapshot>, ads: List<DocumentSnapshot>, m: String,
                         returned: List<DocumentSnapshot>) {
    fun inMonth(d: DocumentSnapshot) = m.isEmpty() || month(d) == m
    val mine = delivered.filter { items(it, id).isNotEmpty() }
    val myAds = ads.filter { it.text("merchantId") == id }
    val shown = mine.filter(::inMonth)
    val sales = shown.sumOf { amounts(it, id, rate).first }
    val fee = shown.sumOf { amounts(it, id, rate).second }
    val adFee = myAds.filter(::inMonth).sumOf { it.num("fee") }
    val allNet = mine.sumOf { amounts(it, id, rate).let { a -> a.first - a.second } } - myAds.sumOf { it.num("fee") }
    val payments = paid.filter { it.text("merchantId") == id }
    Text(name, fontSize = 18.sp)
    val c = LocalContext.current
    val back = returned.filter { inMonth(it) && items(it, id).isNotEmpty() }
    val paidAll = payments.sumOf { it.num("amount") }
    val summary = listOf("عدد الطلبات" to "${shown.size}", "المبيعات" to money(sales), "العمولة" to money(fee),
        "رسوم الإعلانات" to money(adFee), "المرتجعات (${back.size})" to money(back.sumOf { amounts(it, id, rate).first }),
        "المستحق للفترة" to money(sales - fee - adFee), "المسدد (الكل)" to money(paidAll), "المتبقي (الكل)" to money(allNet - paidAll))
    val head = listOf("الطلب", "الحالة", "المبيعات", "العمولة", "الشحن (على العميل)", "الصافي")
    val rows = (shown + back).map { o ->
        val (sale, com) = amounts(o, id, rate)
        val returnedOrder = o.text("status") == "returned"
        listOf(o.text("code"), if (returnedOrder) "مرتجع" else "تم التسليم", money(sale), if (returnedOrder) "0.00" else money(com),
            money(o.num("deliveryFee")), if (returnedOrder) "0.00" else money(sale - com))
    }
    Table(listOf("البيان" to 180.dp, "القيمة" to 120.dp), summary.map { listOf(cell(it.first), cell(it.second)) })
    Table(head.map { it to 110.dp }, rows.map { r -> r.map { cell(it) } })
    payments.filter(::inMonth).forEach { Text("💵 تم سداد ${money(it.num("amount"))} ج.م (${month(it)})", fontSize = 12.sp) }
    Big("🖨️ طباعة الكشف / حفظ PDF") {
        fun row(cells: List<String>) = "<tr>" + cells.joinToString("") { "<td>${android.text.TextUtils.htmlEncode(it)}</td>" } + "</tr>"
        printHtml(c, "كشف حساب $name", "<html dir='rtl'><meta charset='utf-8'><style>table{width:100%;border-collapse:collapse;margin-bottom:16px}td{border:1px solid #999;padding:6px}</style>" +
            "<h2>${android.text.TextUtils.htmlEncode(name)}</h2><p>${m.ifEmpty { "كل الفترات" }}</p><table>" + summary.joinToString("") { row(listOf(it.first, it.second)) } +
            "</table><table>" + row(head) + rows.joinToString("") { row(it) } + "</table><table>" +
            payments.filter(::inMonth).joinToString("") { row(listOf("سداد", money(it.num("amount")), "${month(it)}")) } + "</table></html>")
    }
}

@Composable
fun MerchantStatement(uid: String) {
    val orders = liveDocs("so$uid") { db.collection("orders").whereArrayContains("merchantIds", uid) }
    val paid = liveDocs("sp$uid") { db.collection("settlements").whereEqualTo("merchantId", uid) }
    val ads = liveDocs("sa$uid") { db.collection("ads").whereEqualTo("merchantId", uid) }
    val rates = liveDocs("sr$uid") { db.collection("merchants") }
    val rate = rates.find { it.id == uid }?.num("commission") ?: 0.0
    var m by remember { mutableStateOf("") }
    val delivered = orders.filter { it.text("status") == "delivered" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MonthPicker(delivered, m) { m = it }
        Text("نسبة العمولة: $rate%")
        StoreAccount("كشف حسابي", uid, rate, delivered, paid, ads, m, orders.filter { it.text("status") == "returned" })
    }
}

@Composable
fun AccountingAdmin(store: FirebaseFirestore) {
    val c = LocalContext.current
    val orders = liveDocs("ao") { store.collection("orders") }
    val staff = liveDocs("as") { store.collection("staff") }
    val rates = liveDocs("ar") { store.collection("merchants") }.associate { it.id to it.num("commission") }
    val paid = liveDocs("ap") { store.collection("settlements") }
    val ads = liveDocs("aa") { store.collection("ads") }
    val fees = liveDocs("af") { store.collection("settings") }.find { it.id == "fees" }
    val shops = staff.filter { it.text("role") == "merchant" && it.text("status") == "approved" }
    val delivered = orders.filter { it.text("status") == "delivered" }
    var m by remember { mutableStateOf("") }
    val shown = delivered.filter { m.isEmpty() || month(it) == m }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var delivery by remember(fees?.text("delivery")) { mutableStateOf(fees?.text("delivery").orEmpty()) }
        var wallet by remember(fees?.text("wallet")) { mutableStateOf(fees?.text("wallet").orEmpty()) }
        var insta by remember(fees?.text("instapay")) { mutableStateOf(fees?.text("instapay").orEmpty()) }
        Field(delivery, "رسوم التوصيل") { delivery = it }
        Field(wallet, "رقم المحفظة (فودافون كاش)") { wallet = it }
        Field(insta, "عنوان إنستا باي") { insta = it }
        Big("💾 حفظ الإعدادات") {
            val v = delivery.toDoubleOrNull()
            if (v == null || v < 0) c.toast("اكتب رسوم توصيل صحيحة")
            else store.collection("settings").document("fees")
                .set(mapOf("delivery" to v, "wallet" to wallet.trim(), "instapay" to insta.trim()))
                .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
        }
        MonthPicker(delivered, m) { m = it }
        val totals = shops.map { s -> shown.map { amounts(it, s.id, rates[s.id] ?: 0.0) } }.flatten()
        Text("📊 كشف تجميعي", fontSize = 20.sp)
        Text("إجمالي المبيعات: ${money(totals.sumOf { it.first })} ج.م")
        Text("إجمالي العمولات: ${money(totals.sumOf { it.second })} ج.م")
        Text("إجمالي رسوم التوصيل: ${money(shown.sumOf { it.num("deliveryFee") })} ج.م")
        HorizontalDivider()
        Text("🛵 رسوم التوصيل لكل مندوب", fontSize = 20.sp)
        shown.groupBy { it.text("courierName").ifEmpty { "بدون مندوب" } }.forEach { (name, list) ->
            Text("$name: ${list.size} أوردر — ${money(list.sumOf { it.num("deliveryFee") })} ج.م")
        }
        HorizontalDivider()
        Text("🧾 المتاجر", fontSize = 20.sp)
        shops.forEach { s ->
            val id = s.id
            val rate = rates[id] ?: 0.0
            var input by remember(id, rate) { mutableStateOf(rate.toString()) }
            var pay by remember(id) { mutableStateOf("") }
            StoreAccount(s.text("storeName").ifEmpty { s.text("name") }, id, rate, delivered, paid, ads, m, orders.filter { it.text("status") == "returned" })
            Field(input, "نسبة العمولة %") { input = it }
            TextButton({
                val v = input.toDoubleOrNull()
                if (v == null || v < 0 || v > 100) c.toast("نسبة غير صحيحة")
                else store.collection("merchants").document(id)
                    .set(mapOf("name" to s.text("name"), "commission" to v), SetOptions.merge()).addOnFailureListener(::fail)
            }) { Text("💾 حفظ النسبة") }
            Field(pay, "المبلغ المسدد للتاجر") { pay = it }
            val amount = pay.toDoubleOrNull() ?: 0.0
            if (amount > 0) ConfirmButton("✅ تسجيل السداد", "تأكيد سداد ${money(amount)} ج.م؟") {
                store.collection("settlements").add(mapOf("merchantId" to id, "amount" to amount,
                    "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { pay = ""; notifyUser(id, "💵 تم السداد", "تم سداد ${money(amount)} ج.م من مستحقاتك") }
                    .addOnFailureListener(::fail)
            }
            HorizontalDivider()
        }
    }
}


// كشف حساب متجر واحد مع الطباعة
@Composable
fun StoreReport(merchant: DocumentSnapshot, store: FirebaseFirestore, close: () -> Unit) {
    val c = LocalContext.current
    val id = merchant.id
    val name = merchant.text("storeName").ifEmpty { merchant.text("name") }
    val orders = liveDocs("repOrders$id") { store.collection("orders").whereArrayContains("merchantIds", id) }
    val rate = liveDocs("repRates$id") { store.collection("merchants") }.find { it.id == id }?.num("commission") ?: 0.0
    val paid = liveDocs("repPaid$id") { store.collection("settlements").whereEqualTo("merchantId", id) }
    val ads = liveDocs("repAds$id") { store.collection("ads").whereEqualTo("merchantId", id) }
    var m by remember { mutableStateOf("") }
    fun inMonth(d: DocumentSnapshot) = m.isEmpty() || month(d) == m
    val all = orders.filter { items(it, id).isNotEmpty() }.sortedByDescending { it.text("code") }
    val mine = all.filter(::inMonth)
    val done = mine.filter { it.text("status") == "delivered" }
    val returns = mine.filter { it.text("status") in listOf("returned", "failed") }
    val sales = done.sumOf { amounts(it, id, rate).first }
    val fee = done.sumOf { amounts(it, id, rate).second }
    val adFee = ads.filter(::inMonth).sumOf { it.num("fee") }
    val net = sales - fee - adFee
    val settled = paid.filter(::inMonth).sumOf { it.num("amount") }

    val summary = listOfNotNull(
        "نسبة العمولة الحالية" to "${amount(rate)}%",
        "الأوردرات الناجحة" to "${done.size}",
        "المرتجعات وتعذر التسليم" to "${returns.size} (${money(returns.sumOf { amounts(it, id, rate).first })} ج.م)",
        "الأوردرات الملغية" to "${mine.count { it.text("status") == "cancelled" }}",
        "إجمالي المبيعات" to "${money(sales)} ج.م",
        "العمولة المخصومة" to "${money(fee)} ج.م",
        if (adFee > 0) "رسوم العروض المدفوعة" to "${money(adFee)} ج.م" else null,
        "صافي إيراد التاجر" to "${money(net)} ج.م",
        "المسدد للتاجر في الفترة" to "${money(settled)} ج.م",
        if (m.isEmpty()) "المتبقي للتاجر" to "${money(net - settled)} ج.م" else null)

    val orderHead = listOf("الأوردر", "التاريخ", "الحالة", "قيمة المتجر", "العمولة", "الصافي")
    val orderRows = mine.map { o ->
        val a = amounts(o, id, rate)
        val ok = o.text("status") == "delivered"
        listOf(o.text("code"), orderDate(o), ar(o.text("status")), money(a.first),
            if (ok) money(a.second) else "-", if (ok) money(a.first - a.second) else "-")
    }
    val productHead = listOf("المنتج", "الكمية المباعة", "الإجمالي")
    val productRows = done.flatMap { items(it, id) }.groupBy { "${it["name"]}" }.map { (product, lines) ->
        val qty = lines.sumOf { n(it["qty"]) ?: 0.0 }
        val total = lines.sumOf { (n(it["price"]) ?: 0.0) * (n(it["qty"]) ?: 0.0) }
        Triple(product, qty, total)
    }.sortedByDescending { it.second }.map { listOf(it.first, amount(it.second), money(it.third)) }

    fun html(): String {
        fun esc(s: String) = android.text.TextUtils.htmlEncode(s)
        fun table(head: List<String>, rows: List<List<String>>) = "<table><thead><tr>" +
            head.joinToString("") { "<th>${esc(it)}</th>" } + "</tr></thead><tbody>" +
            rows.joinToString("") { row -> "<tr>" + row.joinToString("") { "<td>${esc(it)}</td>" } + "</tr>" } +
            "</tbody></table>"
        val today = java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(java.util.Date())
        return "<html dir=\"rtl\" lang=\"ar\"><head><meta charset=\"utf-8\"><style>" +
            "body{font-family:sans-serif;font-size:12px}table{width:100%;border-collapse:collapse;margin:8px 0}" +
            "th,td{border:1px solid #999;padding:5px;text-align:right}th{background:#eee}</style></head><body>" +
            "<h2>سوق الجمعة - كشف حساب ${esc(name)}</h2>" +
            "<p>التاجر: ${esc(merchant.text("name"))} | ${esc(merchant.text("phone"))}<br>" +
            "الفترة: ${m.ifEmpty { "الكل" }} | تاريخ الطباعة: $today</p>" +
            table(listOf("البيان", "القيمة"), summary.map { listOf(it.first, it.second) }) +
            "<h3>تفاصيل الأوردرات</h3>" + table(orderHead, orderRows) +
            "<h3>المنتجات المباعة</h3>" + table(productHead, productRows) + "</body></html>"
    }

    fun cells(row: List<String>): List<@Composable () -> Unit> =
        row.map<String, @Composable () -> Unit> { t -> { Text(t, fontSize = 12.sp) } }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(close) { Text("← رجوع لجدول التجار") }
        Text("📄 كشف حساب $name", fontSize = 20.sp)
        MonthPicker(all, m) { m = it }
        Big("🖨️ طباعة الكشف / حفظ PDF") { printHtml(c, "كشف حساب $name", html()) }
        Big("📤 مشاركة الكشف PDF") {
            sharePdf(c, "كشف حساب $name", listOf("التاجر: ${merchant.text("name")} | ${merchant.text("phone")}",
                "الفترة: ${m.ifEmpty { "الكل" }}"), listOf(
                PdfSection("الملخص", listOf("البيان", "القيمة"), summary.map { listOf(it.first, it.second) }),
                PdfSection("تفاصيل الأوردرات", orderHead, orderRows),
                PdfSection("المنتجات المباعة", productHead, productRows)))
        }
        summary.forEach { Text("${it.first}: ${it.second}") }
        Text("تفاصيل الأوردرات", fontSize = 18.sp)
        Table(orderHead.zip(listOf(150.dp, 170.dp, 90.dp, 90.dp, 80.dp, 80.dp)), orderRows.map { cells(it) })
        Text("المنتجات المباعة", fontSize = 18.sp)
        Table(productHead.zip(listOf(170.dp, 100.dp, 100.dp)), productRows.map { cells(it) })
    }
}