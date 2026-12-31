package com.souqelgomaa.app

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import com.google.firebase.firestore.*

// بيتملى من الشاشة الرئيسية عشان الشارات والبنرات تفتح صفحاتها
object TagPage { var go: (String) -> Unit = {} }

// قراءة المستند نفسه (زي إعدادات المتجر)
@Composable
private fun bannersDoc(store: FirebaseFirestore): DocumentSnapshot? {
    var doc by remember { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(store) {
        val l = store.collection("settings").document("banners").addSnapshotListener { s, _ -> if (s != null) doc = s }
        onDispose { l.remove() }
    }
    return doc
}

@Composable
fun OfferStrip(go: (String) -> Unit) {
    val d = bannersDoc(db) ?: return
    // البنر بيظهر لو ليه صورة أو اسم أو منتجات
    val shown = (1..10).filter { n -> d.text("image$n").isNotEmpty() || d.text("title$n").isNotEmpty() ||
        d.text("video$n").isNotEmpty() || Store.products.any { it.extra["offerPage"] == "$n" } }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { n ->
            val image = d.text("image$n").takeUnless { it.startsWith("data:") }.orEmpty()
                .ifEmpty { Store.products.firstOrNull { it.extra["offerPage"] == "$n" }?.image.orEmpty() }
            val tilt = if (d.text("three$n") == "1") {
                val angle by rememberInfiniteTransition(label = "3d").animateFloat(-14f, 14f,
                    infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "angle")
                Modifier.graphicsLayer { rotationY = angle; cameraDistance = 10f * density }
            } else Modifier
            Card(Modifier.width(220.dp).height(320.dp).then(tilt), shape = RoundedCornerShape(18.dp)) {
                Box(Modifier.fillMaxSize()) {
                    if (image.isNotEmpty()) AsyncImage(image, d.text("title$n"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    val video = d.text("video$n")
                    if (video.isNotEmpty()) androidx.compose.ui.viewinterop.AndroidView({ context ->
                        android.widget.VideoView(context).apply {
                            setVideoURI(android.net.Uri.parse(video))
                            setOnPreparedListener { it.isLooping = true; it.setVolume(0f, 0f); start() }
                            setOnErrorListener { _, _, _ -> visibility = android.view.View.GONE; true }
                        }
                    }, Modifier.fillMaxSize())
                    // طبقة شفافة فوق الصورة أو الفيديو عشان الضغطة تفتح الصفحة
                    Box(Modifier.fillMaxSize().clickable { Haptic.tap(); go("offer/$n") })
                    if (d.text("image$n").isEmpty() && video.isEmpty()) Text(d.text("title$n").ifEmpty { "عرض $n" },
                        Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(12.dp), fontSize = 20.sp)
                }
            }
        }
    }
}

// صفحة البنر: صورة عرضية فوق وتحتها منتجات البنر ده بس
@Composable
fun OfferPage(n: String, open: (String) -> Unit) {
    val d = bannersDoc(db)
    val products = Store.products.filter { it.extra["offerPage"] == n }
    val head = listOf(d?.text("header$n").orEmpty(), d?.text("image$n").orEmpty())
        .firstOrNull { it.isNotEmpty() && !it.startsWith("data:") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (head != null) item {
            AsyncImage(head, d?.text("title$n"), Modifier.fillMaxWidth().aspectRatio(2.45f).clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Crop)
        }
        item { Text("المنتجات ←", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (products.isEmpty()) item { Text("لسه مفيش منتجات في العرض ده") }
        items(products.chunked(2)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { OfferCard(it, open, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// كارت عرضي: الكلام يمين والصورة شمال
@Composable
private fun OfferCard(p: Product, open: (String) -> Unit, modifier: Modifier) =
    Card(modifier.pressScale().clickable { open(p.id) }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(3.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProductBadges(p)
                Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.sale < p.price) Text("${p.price} ج.م", fontSize = 10.sp, color = Color.Gray, textDecoration = TextDecoration.LineThrough)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CartButton(p)
                    Text("${p.sale} ج.م", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Green, maxLines = 1)
                }
            }
            ProductImage(p.image, p.name, Modifier.size(70.dp).clip(RoundedCornerShape(12.dp)))
        }
    }

// أرقام عربي ← إنجليزي عشان السعر يتقرأ
private fun number(s: String) = s.trim().map { if (it.isDigit()) Character.digit(it, 10).toString() else if (it == '٫' || it == ',') "." else it.toString() }
    .joinToString("").toDoubleOrNull()

private val TAGS = listOf("isTop" to "أعلى سعراً", "isLow" to "أقل سعراً", "isBest" to "الأكثر مبيعاً", "isToday" to "عرض اليوم")

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Green)
            content()
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChips(on: (String) -> Boolean, toggle: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    TAGS.forEach { (field, label) -> FilterChip(on(field), { toggle(field) }, { Text(label) }) }
}

@Composable
fun BannersAdmin(auth: com.google.firebase.auth.FirebaseAuth, store: FirebaseFirestore, products: List<DocumentSnapshot>) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var n by remember { mutableStateOf(1) }
    var target by remember { mutableStateOf("") }
    var picture by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var sale by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("100") }
    var tags by remember { mutableStateOf(setOf<String>()) }
    var search by remember { mutableStateOf("") }
    var existing by remember { mutableStateOf(false) }
    val d = bannersDoc(store)
    var title by remember(n, d?.text("title$n")) { mutableStateOf(d?.text("title$n").orEmpty()) }
    fun fail(e: Exception) = c.toast("تعذر: ${e.message}")
    fun save(key: String, value: String) {
        store.collection("settings").document("banners").set(mapOf("$key$n" to value), SetOptions.merge())
            .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
    }
    // منتجات اتضافت قبل كده من غير تفعيل
    LaunchedEffect(products) {
        products.filter { it.text("offerPage").isNotEmpty() && it.getBoolean("active") == null }
            .forEach { it.reference.update("active", true) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val user = auth.currentUser
        if (uri != null && user == null) c.toast("سجل دخول المدير تاني")
        if (uri != null) user?.getIdToken(false)?.addOnSuccessListener { token ->
            busy = true
            scope.launch {
                try {
                    val url = withContext(Dispatchers.IO) {
                        upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
                            c.contentResolver.getType(uri) ?: "image/jpeg", token.token!!)
                    }
                    if (target == "product") picture = url else save(target, url)
                } catch (e: Exception) { fail(e) }
                busy = false
            }
        }?.addOnFailureListener(::fail)
    }
    fun choose(what: String) { target = what; pick.launch(if (what == "video") "video/*" else "image/*") }
    var link by remember(n, d?.text("video$n")) { mutableStateOf(d?.text("video$n").orEmpty()) }
    val inside = products.filter { it.text("offerPage") == "$n" }

    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("اختار البنر اللي هتعدله (✅ = فيه محتوى)")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            (1..10).forEach { k ->
                val used = d?.text("image$k").orEmpty().isNotEmpty() || products.any { it.text("offerPage") == "$k" }
                FilterChip(n == k, { n = k; search = ""; existing = false }, { Text("بنر $k" + if (used) " ✅" else "") }, Modifier.padding(2.dp))
            }
        }
        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("⏳ جاري رفع الصورة...") }

        Section("١. شكل البنر رقم $n") {
            Field(title, "اسم العرض") { title = it }
            Button({ save("title", title.trim()) }, Modifier.fillMaxWidth()) { Text("حفظ الاسم") }
            listOf("image" to "صورة الرئيسية (طولية)", "header" to "صورة جوه الصفحة (عرضية)").forEach { (key, label) ->
                val url = d?.text("$key$n").orEmpty()
                Text(label)
                if (url.isNotEmpty()) AsyncImage(url, label, Modifier.fillMaxWidth().height(130.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ choose(key) }) { Text(if (url.isEmpty()) "📷 رفع" else "📷 تغيير") }
                    if (url.isNotEmpty()) TextButton({ save(key, "") }) { Text("مسح الصورة") }
                }
            }
        }

        Section("فيديو أو حركة 3D (اختياري)") {
            FilterChip(d?.text("three$n") == "1", { save("three", if (d?.text("three$n") == "1") "" else "1") }, { Text("🧊 حركة 3D على الصورة") })
            Field(link, "لينك فيديو مباشر (mp4)") { link = it }
            Button({ save("video", link.trim()) }, Modifier.fillMaxWidth()) { Text("حفظ الفيديو (فاضي = من غير فيديو)") }
            OutlinedButton({ choose("video") }, Modifier.fillMaxWidth()) { Text("🎬 رفع فيديو من الموبايل") }
        }

        Section("٢. منتجات البنر (${inside.size})") {
            if (inside.isEmpty()) Text("لسه مفيش منتجات. ضيف من تحت 👇")
            inside.forEach { p ->
                key(p.id) {
                    var offer by remember { mutableStateOf(p.get("offerPrice")?.toString().orEmpty()) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AsyncImage(p.text("imageUrl").ifEmpty { p.text("image") }, null, Modifier.size(56.dp))
                        Text("${p.text("name")}\nقبل الخصم: ${p.get("price")}", Modifier.weight(1f))
                    }
                    Field(offer, "السعر بعد الخصم") { offer = it }
                    TagChips({ p.getBoolean(it) == true }) { p.reference.update(it, p.getBoolean(it) != true).addOnFailureListener(::fail) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({
                            val v = number(offer)
                            if (v == null || v <= 0) c.toast("اكتب سعر صحيح")
                            else p.reference.update("offerPrice", v, "active", true).addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener(::fail)
                        }) { Text("حفظ السعر") }
                        TextButton({ p.reference.update("offerPage", "", "offerPrice", 0).addOnFailureListener(::fail) }) { Text("شيله من البنر") }
                    }
                    HorizontalDivider()
                }
            }
        }

        Section("٣. إضافة منتج جديد") {
            Button({ choose("product") }, Modifier.fillMaxWidth()) { Text(if (picture.isEmpty()) "📷 صورة المنتج" else "✅ الصورة جاهزة (تغيير)") }
            if (picture.isNotEmpty()) AsyncImage(picture, null, Modifier.fillMaxWidth().height(120.dp))
            Field(name, "اسم المنتج") { name = it }
            Field(price, "السعر قبل الخصم") { price = it }
            Field(sale, "السعر بعد الخصم (فاضي = من غير خصم)") { sale = it }
            Field(stock, "الكمية") { stock = it }
            Text("الإشعارات اللي على الكارت")
            TagChips({ it in tags }) { tags = if (it in tags) tags - it else tags + it }
            Button({
                val before = number(price)
                val after = if (sale.isBlank()) before else number(sale)
                val count = number(stock)?.toInt()
                val problem = when {
                    busy -> "استنى الصورة ترفع"
                    picture.isEmpty() -> "ارفع صورة المنتج"
                    name.isBlank() -> "اكتب اسم المنتج"
                    before == null || before <= 0 -> "اكتب السعر قبل الخصم"
                    after == null || after <= 0 || after > before -> "السعر بعد الخصم لازم يكون أقل من قبله"
                    count == null || count < 0 -> "اكتب الكمية"
                    else -> null
                }
                if (problem != null) c.toast(problem)
                else {
                    busy = true
                    val data = mutableMapOf<String, Any>("name" to name.trim(), "price" to before!!, "offerPrice" to after!!,
                        "offerPage" to "$n", "image" to picture, "imageUrl" to picture, "stock" to count!!, "active" to true,
                        "showOnHome" to true, "categoryId" to "", "categoryName" to title, "description" to "",
                        "discountActive" to false, "createdAt" to FieldValue.serverTimestamp())
                    tags.forEach { data[it] = true }
                    store.collection("products").add(data).addOnSuccessListener {
                        busy = false; name = ""; price = ""; sale = ""; picture = ""; tags = emptySet(); c.toast("اتضاف في بنر $n")
                    }.addOnFailureListener { busy = false; fail(it) }
                }
            }, Modifier.fillMaxWidth()) { Text("➕ إضافة المنتج للبنر $n") }
        }

        Section("٤. أو ضيف منتج موجود في المتجر") {
            TextButton({ existing = !existing }) { Text(if (existing) "▲ إخفاء" else "▼ عرض المنتجات") }
            if (existing) {
                Field(search, "بحث بالاسم") { search = it }
                products.filter { it.text("offerPage") != "$n" && it.text("name").contains(search.trim(), true) }.take(30).forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${p.text("name")} — ${p.get("price")}", Modifier.weight(1f))
                        TextButton({
                            p.reference.update("offerPage", "$n", "offerPrice", 0)
                                .addOnSuccessListener { c.toast("اتضاف، حدد سعر الخصم من قسم ٢") }.addOnFailureListener(::fail)
                        }) { Text("➕ ضيف") }
                    }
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
