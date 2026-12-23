@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.sp
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import coil.compose.AsyncImage
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

val Green = Color(0xFF111111) // اللون الأساسي: أسود
val Accent = Color(0xFF006B4F) // الثانوي: أخضر
// الصق هنا Web client ID من Firebase ← Authentication ← Google
const val WEB_CLIENT_ID = ""
const val INSTAPAY = "malielrayes115@instapay"
const val LOGO = "file:///android_asset/logo.png"
val Deep = Color(0xFF111111)
val Gold = Color(0xFFD4A017)
const val ABOUT = "سوق الجمعة سوق مصري في موبايلك: منتجات متنوعة في أقسام مرتبة، عروض وخصومات، تقييم من الإدارة لكل منتج، ادفع عند الاستلام أو بإنستاباي، وتابع طلبك خطوة بخطوة لحد باب البيت. المنتجات الجديدة من التجار بتتراجع من الإدارة قبل ما تظهر لك."
var dark by mutableStateOf(false)
fun Context.view(url: String) = runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    .onFailure { toast("مفيش تطبيق يفتح الرابط") }

val db get() = FirebaseFirestore.getInstance()
val auth get() = FirebaseAuth.getInstance()

data class Product(val id: String, val name: String, val image: String, val category: String,
                   val description: String, val price: Double, val sale: Double,
                   val stock: Int, val specs: String, val rating: Int)
data class Category(val id: String, val name: String, val icon: String, val parent: String, val image: String)

fun DocumentSnapshot.num(k: String) = get(k)?.toString()?.toDoubleOrNull() ?: 0.0
fun DocumentSnapshot.text(k: String) = get(k)?.toString() ?: ""

fun product(d: DocumentSnapshot): Product {
    val price = d.num("price")
    val v = d.num("discountValue")
    val now = Date()
    val start = d.get("discountStartAt") as? com.google.firebase.Timestamp
    val end = d.get("discountEndAt") as? com.google.firebase.Timestamp
    val on = d.getBoolean("discountActive") == true && v > 0 &&
        (start == null || !now.before(start.toDate())) && (end == null || !now.after(end.toDate()))
    val sale = if (!on) price else if (d.text("discountType") == "fixed") price - v else price * (1 - v / 100)
    return Product(d.id, d.text("name"), d.text("imageUrl").ifEmpty { d.text("image") },
        d.text("categoryId"), d.text("description"), price, Math.round(sale.coerceIn(0.0, maxOf(price, 0.0)) * 100) / 100.0,
        d.text("stock").toDoubleOrNull()?.toInt() ?: -1, d.text("specs"), d.num("rating").toInt().coerceIn(0, 5))
}

object Store {
    var products by mutableStateOf(listOf<Product>())
    var categories by mutableStateOf(listOf<Category>())
    var cart by mutableStateOf(mapOf<String, Int>())
    var favs by mutableStateOf(setOf<String>())
    private lateinit var prefs: android.content.SharedPreferences

    fun start(c: Context) {
        if (::prefs.isInitialized) return
        prefs = c.applicationContext.getSharedPreferences("souq", Context.MODE_PRIVATE)
        favs = prefs.getStringSet("favs", emptySet())!!.toSet()
        cart = prefs.getString("cart", "")!!.split(";").filter { "=" in it }
            .associate { it.substringBefore("=") to it.substringAfter("=").toInt() }
        db.collection("products").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) products = s.documents.map(::product)
        }
        db.collection("categories").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) categories = s.documents.map { Category(it.id, it.text("name"), it.text("icon"), it.text("parentId"), it.text("image")) }
        }
    }
    fun qty(id: String, n: Int) {
        val stock = products.find { it.id == id }?.stock ?: -1
        val q = minOf(n, if (stock >= 0) minOf(stock, 50) else 50)
        cart = if (q <= 0) cart - id else if (id in cart || cart.size < 30) cart + (id to q) else cart
        prefs.edit().putString("cart", cart.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }
    fun fav(id: String) {
        favs = if (id in favs) favs - id else favs + id
        prefs.edit().putStringSet("favs", favs).apply()
    }
    fun lines() = cart.mapNotNull { (id, n) -> products.find { it.id == id }?.let { it to n } }
    var coupon by mutableStateOf<DocumentSnapshot?>(null)
    fun total() = lines().sumOf { it.first.sale * it.second }
    fun discount(): Double {
        val d = coupon ?: return 0.0
        val sum = total()
        if (sum < d.num("minOrder")) return 0.0
        val v = if (d.text("type") == "fixed") d.num("value") else sum * d.num("value") / 100
        return Math.round(v.coerceIn(0.0, sum) * 100) / 100.0
    }
    fun applyCoupon(code: String, c: Context) {
        if (auth.currentUser == null) return c.toast("سجّل دخول الأول")
        db.collection("coupons").whereEqualTo("code", code.trim().uppercase()).limit(1).get()
            .addOnSuccessListener { s ->
                val d = s.documents.firstOrNull()
                val now = Date()
                val from = (d?.get("startAt") as? com.google.firebase.Timestamp)?.toDate()
                val to = (d?.get("endAt") as? com.google.firebase.Timestamp)?.toDate()
                val max = d?.num("maxUses") ?: 0.0
                val ok = d != null && d.getBoolean("active") == true && (from == null || !now.before(from)) &&
                    (to == null || !now.after(to)) && (max <= 0 || d.num("usedCount") < max) && total() >= d.num("minOrder")
                coupon = if (ok) d else null
                c.toast(if (ok) "تم تطبيق الكوبون" else "الكوبون غير صالح لهذا الطلب")
            }.addOnFailureListener { c.toast("تعذر تطبيق الكوبون") }
    }
}

fun Context.toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) FirebaseApp.initializeApp(this, FirebaseOptions.Builder()
            .setApiKey("AIzaSyA0unzu0q_DXKIdeek-Wy-Ua_hFDRbzbwg")
            .setApplicationId("1:541725943499:web:d4e8c81179a96a84791d4e")
            .setProjectId("sharkia-shopping").build())
        Store.start(this)
        setContent {
            val colors = if (dark) darkColorScheme(primary = Color(0xFFEDEDED), secondary = Color(0xFF4FCB9F))
                         else lightColorScheme(primary = Green, secondary = Accent, background = Color(0xFFF5F5F5),
                             surfaceVariant = Color.White, surfaceContainer = Color.White,
                             primaryContainer = Color(0xFFE2E2E2), secondaryContainer = Color(0xFFDCEFE7))
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    var splash by remember { mutableStateOf(true) }
                    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) {
                        progress.animateTo(1f, androidx.compose.animation.core.tween(5000,
                            easing = androidx.compose.animation.core.LinearEasing))
                        splash = false
                    }
                    if (splash) Column(Modifier.fillMaxSize().background(Green),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(LOGO, "الشعار", Modifier.size(140.dp).clip(RoundedCornerShape(28.dp)).background(Color.White))
                        Text("سوق الجمعة", color = Color.White, fontSize = 30.sp, modifier = Modifier.padding(16.dp))
                        LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.width(200.dp).padding(bottom = 12.dp), color = Gold)
                        Text("Souq El Gomaa", color = Color.White)
                    } else App()
                }
            }
        }
    }
}

@Composable
fun App() {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"
    val tabs = listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "الأقسام", "🗂️"),
        Triple("all", "التسوق", "🛒"), Triple("favs", "المفضلة", "♡"),
        Triple("support", "خدمة\nالعملاء", "💬"),
        Triple("me", "حسابي", "👤"))
    var admin by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<String?>(null) }
    val c = LocalContext.current
    fun go(r: String) {
        if (r == "home") nav.popBackStack("home", false)
        else nav.navigate(r) { popUpTo("home"); launchSingleTop = true }
    }
    Scaffold(
        floatingActionButton = { if (route == "home") ExtendedFloatingActionButton({ panel = "assistant" }) { Text("🤖 المساعد") } },
        topBar = {
            Header(back = if (tabs.none { it.first == route }) ({ nav.popBackStack(); Unit }) else null,
                go = { r -> if (r in listOf("cart", "messages", "notifications")) panel = r
                    else if (r == "admin") admin = true else if (tabs.any { it.first == r }) go(r) else nav.navigate(r) { launchSingleTop = true } }, home = route == "home")
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (r, label, icon) ->
                    NavigationBarItem(selected = route == r, onClick = { go(r) },
                        label = { Text(label, fontSize = 10.sp, maxLines = 2, lineHeight = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        icon = { Text(icon, fontSize = 20.sp) })
                }
            }
        }
    ) { pad ->
        if (admin) AlertDialog(onDismissRequest = { admin = false }, title = { Text("الإدارة") },
            confirmButton = { TextButton({ admin = false }) { Text("إغلاق") } },
            text = {
                Column {
                    Big("👑 إدارة المدير") { admin = false; nav.navigate("admin") }
                    Big("🛍️ صفحة التاجر") { admin = false; nav.navigate("merchant") }
                    Big("🛵 صفحة المندوب") { admin = false; nav.navigate("courier") }
                }
            })
        Store.products.find { it.id == sheet }?.let { p ->
            ModalBottomSheet(onDismissRequest = { sheet = null }) { Details(p) }
        }
        if (panel == "cart") SouqPanel("🛒 قائمة طلبك", { panel = "" }) {
            Cart({ panel = ""; go("all") }) { panel = ""; nav.navigate(if (auth.currentUser == null) "me" else "checkout") }
        }
        if (panel == "assistant") SouqPanel("🤖 المساعد الآلي", { panel = "" }) { SouqAssistant { id -> panel = ""; sheet = id } }
        if (panel == "messages") SouqPanel("✉️ الرسائل", { panel = "" }) { Inbox("messages") }
        if (panel == "notifications") SouqPanel("🔔 الإشعارات", { panel = "" }) { Inbox("notifications") }
        NavHost(nav, "home", Modifier.padding(pad)) {
            val open = { id: String -> sheet = id }
            composable("home") { Home(open) { nav.navigate(it) } }
            composable("cats") {
                LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Big("🛍️ كل المنتجات") { nav.navigate("all") } }
                    items(Store.categories) { c ->
                        Card(Modifier.padding(6.dp).clickable { nav.navigate("cat/${c.id}") }) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (c.image.isNotEmpty()) AsyncImage(c.image, c.name, Modifier.fillMaxWidth().height(100.dp)
                                    .clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                else Text(c.icon.ifEmpty { "🛍️" }, style = MaterialTheme.typography.displaySmall)
                                Text(c.name)
                            }
                        }
                    }
                }
            }
            composable("cat/{id}") { e ->
                val id = e.arguments?.getString("id")
                val ids = Store.categories.filter { it.parent == id }.map { it.id } + id
                Grid(Store.products.filter { it.category in ids }, open)
            }
            composable("all") { Grid(Store.products, open) }
            composable("admin") { AdminScreen() }
            composable("merchant") { MerchantScreen { go("me") } }
            composable("courier") { CourierScreen { go("me") } }
            composable("settings") { SouqSettings { r -> if (r == "admin") admin = true else if (tabs.any { it.first == r }) go(r) else nav.navigate(r) } }
            composable("support") { Support() }
            composable("food") { SouqFood(open) { id -> Store.qty(id, (Store.cart[id] ?: 0) + 1); panel = "cart" } }
            composable("favs") { Grid(Store.products.filter { it.id in Store.favs }, open) }
            composable("me") { Account({ go("home") }) { nav.navigate("orders") } }
            composable("checkout") { Checkout { go("home") } }
            composable("orders") { Orders { go("all") } }
        }
    }
}

@Composable
fun Big(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(6.dp), shape = RoundedCornerShape(12.dp)) { Text(text) }

@Composable
fun Header(back: (() -> Unit)?, go: (String) -> Unit, home: Boolean) {
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val uid = user?.uid
    var counts by remember(uid) { mutableStateOf(mapOf<String, Int>()) }
    DisposableEffect(uid) {
        val l = if (uid == null) emptyList() else listOf("notifications", "messages").map { n ->
            db.collection(n).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
                if (s != null) counts = counts + (n to s.documents.count { it.getBoolean("read") != true })
            }
        }
        onDispose { l.forEach { it.remove() } }
    }
    Column(Modifier.fillMaxWidth().background(Green).statusBarsPadding()) {
    Box(Modifier.fillMaxWidth().padding(6.dp)) {
        // يمين: صورة العميل وتحتها الإعدادات
        Column(Modifier.align(Alignment.TopStart), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(Color.White).clickable { go("me") }, Alignment.Center) {
                val photo = user?.photoUrl
                if (photo != null) AsyncImage(photo, "صورتك", Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else Text("👤", fontSize = 20.sp)
            }
            Spacer(Modifier.height(10.dp))
            HeaderItem("الإعدادات", "⚙️", 0) { go("settings") }
        }
        // المنتصف: أيقونة المتجر فقط
        AsyncImage(LOGO, "شعار المتجر", Modifier.align(Alignment.TopCenter).size(58.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color.White))
        // شمال: الرسائل والإشعارات وتحتهم السلة
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.CenterHorizontally) {
            Row {
                HeaderItem("الرسائل", "✉️", counts["messages"] ?: 0) { go("messages") }
                HeaderItem("الإشعارات", "🔔", counts["notifications"] ?: 0) { go("notifications") }
            }
            HeaderItem("السلة", "🛒", Store.cart.size) { go("cart") }
        }
        if (back != null) IconButton(back, Modifier.align(Alignment.BottomCenter).padding(top = 60.dp).size(32.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Color.White)
        }
    }
    // القوائم اللي مش موجودة في الشريط السفلي
    if (home) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("food" to "🍽️ المطاعم", "orders" to "📦 طلباتي", "admin" to "🛠️ الإدارة").forEach { (r, t) ->
            TextButton({ go(r) }) { Text(t, color = Color.White) }
        }
    }
    }
}

@Composable
fun SouqPanel(title: String, close: () -> Unit, content: @Composable () -> Unit) =
    androidx.compose.ui.window.Dialog(close, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Card(Modifier.fillMaxWidth(0.93f).fillMaxHeight(0.8f), shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(3.dp, Gold),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)) {
            Row(Modifier.fillMaxWidth().background(Green).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Color.White, fontSize = 20.sp)
                TextButton(close) { Text("✕", color = Gold, fontSize = 20.sp) }
            }
            content()
        }
    }

@Composable
fun SouqSettings(go: (String) -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
    Text("⚙️ الإعدادات", fontSize = 22.sp)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("الوضع الليلي", Modifier.weight(1f))
        Switch(dark, { dark = it })
    }
    Big("👤 حسابي") { go("me") }
    Big("📦 طلباتي") { go("orders") }
    Big("🍽️ المطاعم") { go("food") }
    Big("🛠️ الإدارة") { go("admin") }
    Big("💬 خدمة العملاء وعن المتجر") { go("support") }
}

@Composable
fun HeaderItem(label: String, icon: String, count: Int, onClick: () -> Unit) =
    Column(Modifier.width(48.dp).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) { Text(icon, fontSize = 15.sp, color = Color.White) }
        Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }

@Composable
fun Home(open: (String) -> Unit, go: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("الكل") }
    val c = LocalContext.current
    val voice = souqVoice { q = it }
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(10.dp), singleLine = true,
            shape = RoundedCornerShape(16.dp), placeholder = { Text("ابحث عن منتج، ماركة أو قسم...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { val focus = androidx.compose.ui.platform.LocalFocusManager.current
                Row { TextButton(voice) { Text("🎤", fontSize = 20.sp) }; TextButton({ focus.clearFocus() }) { Text("بحث") } } })
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            listOf("الكل", "العروض", "الأرخص", "الأغلى").forEach { k ->
                FilterChip(sort == k, { sort = k }, { Text(k) }, Modifier.padding(3.dp))
            }
        }
        Grid(Store.products.filter { p ->
            p.name.contains(q.trim(), true) || Store.categories.any { it.id == p.category && it.name.contains(q.trim()) }
        }.let { list ->
            when (sort) {
                "العروض" -> list.filter { it.sale < it.price }
                "الأرخص" -> list.sortedBy { it.sale }
                "الأغلى" -> list.sortedByDescending { it.sale }
                else -> list
            }
        }, open, header = { Column {
            SouqAds { go("all") }
            Banner { go("all") }
            SouqMeet(Modifier.fillMaxWidth().height(220.dp)) { go("food") }
            Text("المنتجات", Modifier.padding(12.dp), fontSize = 22.sp)
        } }) {
            var about by remember { mutableStateOf(false) }
            if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("عن المتجر") },
                text = { Text(ABOUT) },
                confirmButton = { TextButton({ about = false }) { Text("إغلاق") } })
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SouqContacts()
                TextButton({ about = true }) { Text("عن المتجر") }
                Text("© 2026 Souq El Gomaa — سوق الجمعة", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun Inbox(collection: String) {
    val uid = auth.currentUser?.uid
    if (uid == null) { Text("سجّل دخول من «حسابي» الأول", Modifier.padding(24.dp)); return }
    var list by remember(collection) { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(collection) {
        val l = db.collection(collection).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
            if (s != null) list = s.documents.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L }
        }
        onDispose { l.remove() }
    }
    if (list.isEmpty()) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (collection == "messages") "💌" else "🔕", fontSize = 64.sp)
        Text("مفيش حاجة جديدة")
    } else LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list) { d ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Gold)) {
                Row(Modifier.padding(12.dp)) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Green), Alignment.Center) {
                        Text(if (collection == "messages") "✉️" else "🔔")
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(d.text("title"), fontSize = 17.sp)
                        Text(d.text("body"))
                        Text(d.text("date"), fontSize = 11.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
fun Grid(list: List<Product>, open: (String) -> Unit, header: (@Composable () -> Unit)? = null, footer: (@Composable () -> Unit)? = null) {
    if (list.isEmpty() && footer == null) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("مفيش منتجات هنا") }
    else LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(6.dp)) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("مفيش منتجات هنا", Modifier.padding(30.dp)) }
        items(list, key = { it.id }) { p ->
            Card(Modifier.padding(5.dp).clickable { open(p.id) }) {
                Box {
                    AsyncImage(p.image, p.name, Modifier.fillMaxWidth().height(150.dp))
                    if (p.sale < p.price && p.price > 0)
                        Badge(Modifier.padding(6.dp)) { Text("خصم ${Math.round((1 - p.sale / p.price) * 100)}%") }
                }
                Column(Modifier.padding(8.dp)) {
                    Text(p.name, maxLines = 1)
                    Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary)
                    Text(if (p.sale < p.price) "${p.price} ج.م" else " ",
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, fontSize = 12.sp)
                    if (p.rating > 0) Text("★".repeat(p.rating) + "☆".repeat(5 - p.rating), color = Gold, fontSize = 13.sp)
                    Text(if (p.stock == 0) "نفدت الكمية" else if (p.stock > 0) "المتوفر: ${p.stock}" else " ", fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ Store.fav(p.id) }) {
                            Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة")
                        }
                        TextButton({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1) }, enabled = p.stock != 0) { Text("أضف للسلة") }
                    }
                }
            }
        }
        if (footer != null) item(span = { GridItemSpan(maxLineSpan) }) { footer() }
    }
}

@Composable
fun Details(p: Product) {
    val c = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            AsyncImage(p.image, p.name, Modifier.fillMaxWidth().height(320.dp))
            Text(p.name, style = MaterialTheme.typography.headlineSmall)
            Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary)
            if (p.sale < p.price) Text("بدل ${p.price} ج.م")
            if (p.rating > 0) Text("تقييم الإدارة: " + "★".repeat(p.rating) + "☆".repeat(5 - p.rating), color = Gold)
            if (p.stock >= 0) Text(if (p.stock == 0) "نفدت الكمية" else "الكمية المتوفرة: ${p.stock}")
            Text(p.description, Modifier.padding(vertical = 12.dp))
            if (p.specs.isNotBlank()) Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("📋 المواصفات", fontSize = 18.sp)
                    p.specs.lines().filter { it.isNotBlank() }.forEach { Text("• $it") }
                }
            }
            Button({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1); c.toast("اتضاف للسلة") }, Modifier.fillMaxWidth(), enabled = p.stock != 0) { Text("أضف للسلة") }
            OutlinedButton({
                c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "${p.name} - ${p.sale} ج.م | سوق الجمعة"), "مشاركة"))
            }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Share, null); Text(" مشاركة") }
        }
    }
}

@Composable
fun Cart(shop: () -> Unit, checkout: () -> Unit) {
    val c = LocalContext.current
    var code by remember { mutableStateOf("") }
    val lines = Store.lines()
    if (lines.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(160.dp).clip(RoundedCornerShape(80.dp)).background(Green.copy(alpha = 0.12f)),
                Alignment.Center) { Text("🛒", fontSize = 72.sp) }
            Text("سلتك فاضية", fontSize = 24.sp, modifier = Modifier.padding(top = 20.dp))
            Text("اكتشف المنتجات والعروض واملأ سلتك", Modifier.padding(8.dp))
            Big("قم بالتسوق واملأ السلة 🛍️", shop)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(lines) { (p, n) ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(p.image, p.name, Modifier.size(70.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(p.name, maxLines = 2)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ Store.qty(p.id, n - 1) }) { Text("−", fontSize = 20.sp) }
                            Text("$n")
                            TextButton({ Store.qty(p.id, n + 1) }) { Text("+", fontSize = 20.sp) }
                        }
                    }
                    Box(Modifier.width(1.dp).height(50.dp).background(Color.LightGray))
                    Text("${"%.2f".format(p.sale * n)} ج.م", Modifier.padding(start = 8.dp),
                        color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(code, { code = it }, Modifier.weight(1f), label = { Text("أدخل كود الخصم") })
                Button({ Store.applyCoupon(code, c) }, Modifier.padding(start = 8.dp)) { Text("تطبيق") }
            }
            Text("إجمالي المنتجات: ${"%.2f".format(Store.total())} ج.م")
            if (Store.discount() > 0) Text("خصم الكوبون: ${Store.discount()} ج.م")
            Text("الإجمالي النهائي: ${"%.2f".format(Store.total() - Store.discount())} ج.م", fontSize = 20.sp)
            Big("إتمام الطلب", checkout)
        }
    }
}

@Composable
fun Field(value: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })

@Composable
fun Account(guest: () -> Unit, orders: () -> Unit) {
    val c = LocalContext.current
    var user by remember { mutableStateOf(auth.currentUser) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun done(t: com.google.android.gms.tasks.Task<com.google.firebase.auth.AuthResult>) {
        busy = false
        if (!t.isSuccessful) return c.toast("تعذر: ${t.exception?.localizedMessage}")
        user = auth.currentUser
        if (register) db.collection("customers").document(user!!.uid).set(mapOf(
            "name" to name.trim(), "phone" to phone.trim(), "email" to email.trim(),
            "createdAt" to FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge())
        c.toast("مرحبًا بك ${name.trim()}")
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AsyncImage(LOGO, "الشعار", Modifier.height(110.dp).fillMaxWidth())
        if (user == null) {
            Text("أهلاً بك، اختر طريقة المتابعة")
            Field(email, "البريد الإلكتروني") { email = it }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            if (register) {
                Field(name, "الاسم") { name = it }
                Field(phone, "الموبايل") { phone = it }
            }
            Button({
                if (email.isBlank() || pass.length < 6 || (register && name.length < 2)) c.toast("كمّل البيانات (كلمة المرور 6 على الأقل)")
                else {
                    busy = true
                    val task = if (register) auth.createUserWithEmailAndPassword(email.trim(), pass)
                               else auth.signInWithEmailAndPassword(email.trim(), pass)
                    task.addOnCompleteListener { done(it) }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (register) "إنشاء الحساب" else "تسجيل الدخول") }
            OutlinedButton({ register = !register }, Modifier.fillMaxWidth()) {
                Text(if (register) "عندي حساب" else "إنشاء حساب جديد")
            }
            TextButton({
                if (email.isBlank()) c.toast("اكتب الإيميل الأول")
                else auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener {
                    c.toast(if (it.isSuccessful) "بعتنالك رابط على الإيميل" else "تعذر الإرسال")
                }
            }) { Text("نسيت كلمة المرور؟") }
            SouqGoogleButton { user = auth.currentUser }
            OutlinedButton(guest, Modifier.fillMaxWidth()) { Text("المتابعة كزائر") }
        } else {
            Text("مرحبًا ${user?.email}")
            Button(orders, Modifier.fillMaxWidth()) { Text("طلباتي") }
            OutlinedButton({ auth.signOut(); googleClient(c)?.signOut(); user = null }, Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
        }
    }
}

@Composable
fun Checkout(done: () -> Unit) {
    val c = LocalContext.current
    var f by remember { mutableStateOf(List(5) { "" }) }
    var busy by remember { mutableStateOf(false) }
    var insta by remember { mutableStateOf(false) }
    var ref by remember { mutableStateOf("") }
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val labels = listOf("الاسم", "الموبايل", "المحافظة", "المدينة", "العنوان")
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            labels.forEachIndexed { i, l -> Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } } }
            Text("طريقة الدفع", fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(!insta, { insta = false }, { Text("💵 الدفع عند الاستلام") }, Modifier.padding(4.dp))
                FilterChip(insta, { insta = true }, { Text("📲 إنستاباي") }, Modifier.padding(4.dp))
            }
            if (insta) Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("حوّل ${"%.2f".format(Store.total() - Store.discount())} ج.م على:")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(INSTAPAY, Modifier.weight(1f), fontSize = 17.sp)
                        TextButton({ clip.setText(androidx.compose.ui.text.AnnotatedString(INSTAPAY)); c.toast("اتنسخ") }) { Text("📋 نسخ") }
                    }
                    Field(ref, "رقم العملية أو آخر 4 أرقام") { ref = it }
                }
            }
            Button({
                val user = auth.currentUser
                val lines = Store.lines()
                if (user == null || lines.isEmpty() || f[0].length < 2 || f[1].length < 8 || f[3].length < 2 || f[4].length < 5) {
                    c.toast("كمّل البيانات")
                } else if (insta && ref.count { it.isDigit() } < 4) {
                    c.toast("اكتب رقم العملية أو آخر 4 أرقام")
                } else {
                    busy = true
                    db.collection("orders").add(mapOf(
                        "code" to "SH${System.currentTimeMillis()}", "userId" to user.uid, "customerEmail" to (user.email ?: ""),
                        "name" to f[0], "phone" to f[1], "governorate" to f[2], "city" to f[3], "address" to f[4],
                        "pay" to if (insta) "إنستاباي" else "الدفع عند الاستلام", "payRef" to if (insta) ref.trim() else "", "total" to Store.total() - Store.discount(), "subtotal" to Store.total(),
                        "coupon" to (if (Store.discount() > 0) Store.coupon?.text("code") else null),
                        "couponDiscount" to Store.discount(),
                        "items" to lines.map { (p, n) -> mapOf("id" to p.id, "name" to p.name, "price" to p.sale, "qty" to n, "quantity" to n) },
                        "date" to java.text.DateFormat.getDateTimeInstance().format(Date()), "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp()
                    )).addOnSuccessListener { lines.forEach { Store.qty(it.first.id, 0) }; c.toast("تم إرسال طلبك"); Store.coupon = null; done() }
                        .addOnFailureListener { busy = false; c.toast("تعذر إرسال الطلب") }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text("تأكيد الطلب") }
        }
    }
}

@Composable
fun Orders(shop: () -> Unit) {
    var loaded by remember { mutableStateOf<List<DocumentSnapshot>?>(null) }
    DisposableEffect(Unit) {
        val l = db.collection("orders").whereEqualTo("userId", auth.currentUser?.uid)
            .addSnapshotListener { s, _ -> if (s != null) loaded = s.documents.sortedByDescending { it.text("code") } }
        onDispose { l.remove() }
    }
    val list = loaded ?: return Text("جاري التحميل...", Modifier.padding(24.dp))
    if (list.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(160.dp).clip(RoundedCornerShape(80.dp)).background(Gold.copy(alpha = 0.15f)),
                Alignment.Center) { Text("📦", fontSize = 72.sp) }
            Text("مفيش طلبات لسه", fontSize = 24.sp, modifier = Modifier.padding(16.dp))
            Big("قم بالتسوق واملأ السلة 🛍️", shop)
        }
        return
    }
    LazyColumn {
        items(list) { o ->
            var show by remember { mutableStateOf(false) }
            val steps = listOf("pending" to "قيد المراجعة", "confirmed" to "تم التأكيد",
                "preparing" to "جاري التجهيز", "shipped" to "في الطريق", "delivered" to "تم التسليم")
            val at = steps.indexOfFirst { it.first == o.text("status") }
            val label = if (at >= 0) steps[at].second else if (o.text("status") == "cancelled") "ملغي" else o.text("status")
            Card(Modifier.fillMaxWidth().padding(8.dp).clickable { show = !show }) {
                Column(Modifier.padding(14.dp)) {
                    Text("${o.text("code")} — ${o.text("total")} ج.م")
                    Text("${o.text("date")} | $label")
                    if (at >= 0) LinearProgressIndicator(progress = { (at + 1f) / steps.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (show) {
                        steps.forEachIndexed { i, step -> Text((if (i <= at) "✅ " else "⚪ ") + step.second) }
                        (o.get("items") as? List<*>)?.filterIsInstance<Map<*, *>>()?.forEach {
                            Text("• ${it["name"]} × ${it["qty"]}")
                        }
                        Text("العنوان: ${o.text("city")} - ${o.text("address")}")
                    }
                }
            }
        }
    }
}

@Composable
fun Banner(shop: () -> Unit) {
    val c = LocalContext.current
    val slides = remember { c.assets.list("slides")?.sorted().orEmpty() }
    var i by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (slides.size > 1) { kotlinx.coroutines.delay(3500); i = (i + 1) % slides.size } }
    Box(Modifier.fillMaxWidth().height(230.dp).padding(6.dp).clip(RoundedCornerShape(20.dp)).background(Deep),
        Alignment.BottomCenter) {
        androidx.compose.animation.Crossfade(i, animationSpec = androidx.compose.animation.core.tween(900), label = "slides") { n ->
            if (slides.isNotEmpty()) AsyncImage("file:///android_asset/slides/${slides[n]}", null,
                Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        Button(shop, Modifier.padding(12.dp)) { Text("التسوق الآن") }
    }
}

@Composable
fun DeliveryInfo(shop: () -> Unit) = Column(Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
    Text("🚚", fontSize = 72.sp)
    Text("توصيل للمنزل", fontSize = 24.sp)
    Text("اطلب من مكانك والمندوب يوصلك", Modifier.padding(12.dp))
    Big("تسوق الآن", shop)
}

@Composable
fun Support() {
    val c = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("💬", fontSize = 56.sp)
        Text("أهلاً بيك، إحنا في خدمتك", fontSize = 22.sp)
        Text("رأيك يهمنا، وأي سؤال أو مشكلة في طلبك كلمنا وهنساعدك.")
        SouqContacts()
        listOf("📌 إرشادات المتجر" to "• راجع المواصفات والكمية قبل الطلب.\n• اكتب العنوان ورقم الموبايل بدقة.\n• في إنستاباي احتفظ برقم العملية لحد ما تستلم.\n• افحص طلبك وقت الاستلام.\n• متشاركش كلمة المرور مع حد.",
            "⭐ عن سوق الجمعة" to ABOUT).forEach { (title, text) ->
            Card(Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, Gold)) {
                Column(Modifier.padding(16.dp)) {
                    Text(title, fontSize = 18.sp)
                    Text(text, Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
fun SouqContacts() {
    val c = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(horizontal = 8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Gold)) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("خدمة العملاء", fontSize = 15.sp)
            Row(Modifier.fillMaxWidth()) {
                listOf(Triple("📞 اتصال", "01008409868", "tel:01008409868"),
                    Triple("💬 واتساب", "01008409868", "https://wa.me/2001008409868"),
                    Triple("☎️ أرضي", "0553839105", "tel:0553839105")).forEach { (t, n, url) ->
                    Column(Modifier.weight(1f).clickable { c.view(url) }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t, fontSize = 12.sp)
                        Text(n, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

fun meetImages(c: Context) = c.assets.list("meet")?.sorted().orEmpty().map { "file:///android_asset/meet/$it" }

@Composable
fun SouqMeet(modifier: Modifier, order: () -> Unit) {
    val c = LocalContext.current
    val images = remember { meetImages(c) }
    var i by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (images.size > 1) { kotlinx.coroutines.delay(4000); i = (i + 1) % images.size } }
    // حركة تقريب بطيئة زي السينما
    val zoom by androidx.compose.animation.core.rememberInfiniteTransition(label = "meet").animateFloat(1f, 1.18f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(4000),
            androidx.compose.animation.core.RepeatMode.Reverse), label = "zoom")
    Box(modifier.padding(6.dp).clip(RoundedCornerShape(20.dp)).background(Deep), Alignment.BottomCenter) {
        if (images.isEmpty()) Text("🍖🍗🥘", Modifier.align(Alignment.Center), fontSize = 44.sp)
        else androidx.compose.animation.Crossfade(i, animationSpec = androidx.compose.animation.core.tween(900), label = "meetSlides") { n ->
            AsyncImage(images[n], "مأكولات", Modifier.fillMaxSize().scale(zoom),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        Button(order, Modifier.padding(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)) {
            Text("اطلب الآن 🍽️")
        }
    }
}

@Composable
fun SouqFood(open: (String) -> Unit, order: (String) -> Unit) {
    val roots = Store.categories.filter { k -> listOf("مأكولات", "مطاعم", "أكل", "طعام").any { it in k.name } }.map { it.id }
    val ids = roots + Store.categories.filter { it.parent in roots }.map { it.id }
    val food = Store.products.filter { it.category in ids }
    val c = LocalContext.current
    val images = remember { meetImages(c) }
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                images.forEach {
                    AsyncImage(it, "مأكولات", Modifier.size(260.dp, 180.dp).padding(4.dp).clip(RoundedCornerShape(18.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                }
            }
            Text("🍽️ المأكولات", fontSize = 22.sp)
        }
        if (food.isEmpty()) item { Text("الأكل لسه ما اتضافش، تابعنا قريب 😋", Modifier.padding(20.dp)) }
        items(food, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth().clickable { open(p.id) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(p.image, p.name, Modifier.size(90.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(p.name)
                        Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.secondary)
                    }
                    Button({ order(p.id) }, enabled = p.stock != 0) { Text("⚡ فوري") }
                }
            }
        }
    }
}

@Composable
fun souqVoice(onText: (String) -> Unit): () -> Unit {
    val c = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    return {
        runCatching {
            launcher.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-EG"))
        }.onFailure { c.toast("البحث الصوتي مش متاح على الموبايل ده") }
    }
}

// مساعد بردود جاهزة وبحث في المنتجات (مش ذكاء اصطناعي)
@Composable
fun SouqAssistant(open: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    val voice = souqVoice { q = it; asked = it }
    val answer = when {
        asked.isBlank() -> "أهلاً! اسألني عن الدفع أو التوصيل أو طلبك، أو اكتب اسم منتج."
        listOf("دفع", "انستا", "إنستا", "فلوس").any { it in asked } -> "الدفع عند الاستلام، أو إنستاباي على $INSTAPAY وتكتب رقم العملية."
        listOf("توصيل", "يوصل").any { it in asked } -> "التوصيل لحد البيت. اكتب عنوانك بدقة وانت بتأكد الطلب."
        listOf("طلبي", "طلباتي", "الأوردر").any { it in asked } -> "تابع حالة طلبك من «طلباتي»."
        else -> ""
    }
    val found = if (answer.isEmpty()) Store.products.filter { p ->
        asked.split(" ").any { it.length > 2 && p.name.contains(it, true) } }.take(10) else emptyList()
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card { Text(answer.ifEmpty { if (found.isEmpty()) "مش لاقي إجابة. كلم خدمة العملاء 01008409868" else "لقيتلك دول:" },
                    Modifier.padding(12.dp)) }
            }
            items(found) { p -> OutlinedButton({ open(p.id) }, Modifier.fillMaxWidth()) { Text("${p.name} — ${p.sale} ج.م") } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("اكتب سؤالك") })
            TextButton(voice) { Text("🎤", fontSize = 20.sp) }
            Button({ asked = q.trim() }) { Text("إرسال") }
        }
    }
}

// إعلانات العروض: بتظهر لحد وقت انتهائها
@Composable
fun SouqAds(open: () -> Unit) {
    var ads by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        val l = db.collection("ads").whereEqualTo("active", true)
            .addSnapshotListener { s, _ -> if (s != null) ads = s.documents }
        onDispose { l.remove() }
    }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
    Column {
        ads.forEach { a ->
            val left = ((a.getTimestamp("endAt")?.toDate()?.time ?: 0L) - now) / 1000
            if (left > 0) Card(Modifier.fillMaxWidth().padding(6.dp).clickable { open() }, shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, Gold)) {
                AsyncImage(a.text("image"), a.text("title"), Modifier.fillMaxWidth().height(170.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                Text("🔥 ${a.text("title")}", Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), fontSize = 18.sp)
                val days = left / 86400
                Text("⏳ ينتهي خلال " + (if (days > 0) "$days يوم و " else "") +
                    "%02d:%02d:%02d".format(left % 86400 / 3600, left % 3600 / 60, left % 60),
                    Modifier.padding(12.dp), color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}