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

val Green = Color(0xFF006B4F)
// الصق هنا Web client ID من Firebase ← Authentication ← Google
const val WEB_CLIENT_ID = ""
const val INSTAPAY = "malielrayes115@insta"
const val SITE = "https://mohamedelrayes243-dotcom.github.io/Sharkia-Shopping/"
const val LOGO = "file:///android_asset/logo.png"
val Deep = Color(0xFF063D2E)
var dark by mutableStateOf(false)
fun Context.view(url: String) = runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    .onFailure { toast("مفيش تطبيق يفتح الرابط") }

val db get() = FirebaseFirestore.getInstance()
val auth get() = FirebaseAuth.getInstance()

data class Product(val id: String, val name: String, val image: String, val category: String,
                   val description: String, val price: Double, val sale: Double)
data class Category(val id: String, val name: String, val icon: String, val parent: String)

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
        d.text("categoryId"), d.text("description"), price, Math.round(sale.coerceIn(0.0, maxOf(price, 0.0)) * 100) / 100.0)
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
            if (s != null) categories = s.documents.map { Category(it.id, it.text("name"), it.text("icon"), it.text("parentId")) }
        }
    }
    fun qty(id: String, n: Int) {
        cart = if (n <= 0) cart - id else if (id in cart || cart.size < 30) cart + (id to minOf(n, 50)) else cart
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
            val colors = if (dark) darkColorScheme(primary = Color(0xFF4FCB9F))
                         else lightColorScheme(primary = Green, background = Color(0xFFF4F7F5), surfaceVariant = Color.White, surfaceContainer = Color.White)
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    var splash by remember { mutableStateOf(true) }
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); splash = false }
                    if (splash) Column(Modifier.fillMaxSize().background(Green),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(LOGO, "الشعار", Modifier.size(140.dp).clip(RoundedCornerShape(28.dp)).background(Color.White))
                        Text("سوق الجمعة", color = Color.White, fontSize = 30.sp, modifier = Modifier.padding(16.dp))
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
        Triple("all", "التسوق", "🛒"), Triple("support", "خدمة العملاء", "💬"),
        Triple("me", "حسابي", "👤"))
    var admin by remember { mutableStateOf(false) }
    val c = LocalContext.current
    fun go(r: String) {
        if (r == "home") nav.popBackStack("home", false)
        else nav.navigate(r) { popUpTo("home"); launchSingleTop = true }
    }
    Scaffold(
        topBar = {
            Header(back = if (tabs.none { it.first == route }) ({ nav.popBackStack(); Unit }) else null,
                go = { r -> if (r == "admin") admin = true else if (tabs.any { it.first == r }) go(r) else nav.navigate(r) { launchSingleTop = true } },
                home = route == "home")
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (r, label, icon) ->
                    NavigationBarItem(selected = route == r, onClick = { go(r) },
                        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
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
        NavHost(nav, "home", Modifier.padding(pad)) {
            val open = { id: String -> nav.navigate("product/$id") }
            composable("home") { Home(open) { nav.navigate(it) } }
            composable("cats") {
                LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Big("🛍️ كل المنتجات") { nav.navigate("all") } }
                    items(Store.categories) { c ->
                        Card(Modifier.padding(6.dp).clickable { nav.navigate("cat/${c.id}") }) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(c.icon.ifEmpty { "🛍️" }, style = MaterialTheme.typography.displaySmall)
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
            composable("settings") { SouqSettings { r -> if (r == "admin") admin = true else nav.navigate(r) } }
            composable("support") { Support() }
            composable("food") {
                val roots = Store.categories.filter { "مأكولات" in it.name || "مطاعم" in it.name }.map { it.id }
                val ids = roots + Store.categories.filter { it.parent in roots }.map { it.id }
                Grid(Store.products.filter { it.category in ids }, open)
            }
            composable("notifications") { Inbox("notifications") }
            composable("messages") { Inbox("messages") }
            composable("favs") { Grid(Store.products.filter { it.id in Store.favs }, open) }
            composable("product/{id}") { e ->
                Store.products.find { it.id == e.arguments?.getString("id") }?.let { Details(it) }
            }
            composable("cart") { Cart({ nav.navigate("all") }) { nav.navigate(if (auth.currentUser == null) "me" else "checkout") } }
            composable("me") { Account({ go("home") }) { nav.navigate("orders") } }
            composable("checkout") { Checkout { go("home") } }
            composable("orders") { Orders() }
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
    var saved by remember(uid) { mutableStateOf("") }
    var counts by remember(uid) { mutableStateOf(mapOf<String, Int>()) }
    DisposableEffect(uid) {
        val l = if (uid == null) emptyList() else listOf("notifications", "messages").map { n ->
            db.collection(n).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
                if (s != null) counts = counts + (n to s.documents.count { it.getBoolean("read") != true })
            }
        } + db.collection("customers").document(uid).addSnapshotListener { s, _ -> saved = s?.getString("name") ?: "" }
        onDispose { l.forEach { it.remove() } }
    }
    val name = saved.ifBlank { user?.displayName.orEmpty() }
        .ifBlank { user?.email?.substringBefore("@") ?: "زائر" }
    Column(Modifier.fillMaxWidth().background(Green).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            HeaderItem("الرسائل", "✉️", counts["messages"] ?: 0) { go("messages") }
            HeaderItem("الإشعارات", "🔔", counts["notifications"] ?: 0) { go("notifications") }
            HeaderItem("الإعدادات", "⚙️", 0) { go("settings") }
            HeaderItem(if (dark) "نهاري" else "ليلي", if (dark) "☀️" else "🌙", 0) { dark = !dark }
            HeaderItem("السلة", "🛒", Store.cart.size) { go("cart") }
            HeaderItem("المفضلة", "♡", Store.favs.size) { go("favs") }
        }
        Box(Modifier.fillMaxWidth().padding(8.dp)) {
            Column(Modifier.align(Alignment.CenterStart).width(80.dp).clickable { go("me") },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White), Alignment.Center) {
                    val photo = user?.photoUrl
                    if (photo != null) AsyncImage(photo, "صورتك", Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    else Text("👤", fontSize = 20.sp)
                }
                Text(name, color = Color.White, fontSize = 11.sp, maxLines = 1)
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("سوق الجمعة", color = Color.White, fontSize = 20.sp)
                AsyncImage(LOGO, "شعار المتجر", Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color.White))
            }
            if (back != null) IconButton(back, Modifier.align(Alignment.CenterEnd)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Color.White)
            }
        }
        if (home) Row(Modifier.fillMaxWidth().background(Color(0xFF045A42)).horizontalScroll(rememberScrollState())) {
            listOf("home" to "الرئيسية", "cats" to "كل الأقسام", "all" to "المنتجات", "food" to "المطاعم",
                "orders" to "طلباتي", "admin" to "الإدارة").forEach { (r, t) ->
                TextButton({ go(r) }) { Text(t, color = Color.White) }
            }
        }
    }
}

@Composable
fun SouqSettings(go: (String) -> Unit) = Column(Modifier.fillMaxSize().padding(16.dp)) {
    Text("⚙️ الإعدادات", fontSize = 22.sp)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("الوضع الليلي", Modifier.weight(1f))
        Switch(dark, { dark = it })
    }
    Big("👤 حسابي") { go("me") }
    Big("📦 طلباتي") { go("orders") }
    Big("🛠️ الإدارة") { go("admin") }
    Big("💬 خدمة العملاء") { go("support") }
}

@Composable
fun HeaderItem(label: String, icon: String, count: Int, onClick: () -> Unit) =
    Column(Modifier.width(56.dp).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) { Text(icon, fontSize = 15.sp, color = Color.White) }
        Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }

@Composable
fun Home(open: (String) -> Unit, go: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("الكل") }
    val c = LocalContext.current
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(10.dp), singleLine = true,
            shape = RoundedCornerShape(16.dp), placeholder = { Text("ابحث عن منتج، ماركة أو قسم...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { val focus = androidx.compose.ui.platform.LocalFocusManager.current; TextButton({ focus.clearFocus() }) { Text("بحث") } })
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
            Banner { go("all") }
            Text("المنتجات", Modifier.padding(12.dp), fontSize = 22.sp)
        } }) {
            var about by remember { mutableStateOf(false) }
            if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("عن المتجر") },
                text = { Text("سوق الجمعة: كل احتياجاتك في مكان واحد مع توصيل للمنزل.") },
                confirmButton = { TextButton({ about = false }) { Text("إغلاق") } })
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(Deep).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🚚 توصيل للمنزل", color = Color.White)
                Text("خدمة العملاء", color = Color.White, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
                Big("اتصال: 01008409868") { c.view("tel:01008409868") }
                Big("واتساب: 01008409868") { c.view("https://wa.me/2001008409868") }
                Big("اتصال: 0553839105") { c.view("tel:0553839105") }
                Big("عن المتجر") { about = true }
                Text("© 2026 Souq El Gomaa — سوق الجمعة", color = Color.White)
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
        val l = db.collection(collection).whereEqualTo("userId", uid)
            .addSnapshotListener { s, _ -> if (s != null) list = s.documents }
        onDispose { l.remove() }
    }
    if (list.isEmpty()) Text("مفيش حاجة لسه", Modifier.padding(24.dp))
    else LazyColumn {
        items(list) { d ->
            ListItem(headlineContent = { Text(d.text("title")) },
                supportingContent = { Text(d.text("body") + "\n" + d.text("date")) })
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ Store.fav(p.id) }) {
                            Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة")
                        }
                        TextButton({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1) }) { Text("أضف للسلة") }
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
            Text(p.description, Modifier.padding(vertical = 12.dp))
            Button({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1); c.toast("اتضاف للسلة") }, Modifier.fillMaxWidth()) { Text("أضف للسلة") }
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
                        Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary)
                    }
                    TextButton({ Store.qty(p.id, n - 1) }) { Text("−", fontSize = 20.sp) }
                    Text("$n")
                    TextButton({ Store.qty(p.id, n + 1) }) { Text("+", fontSize = 20.sp) }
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
fun Orders() {
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    DisposableEffect(Unit) {
        val l = db.collection("orders").whereEqualTo("userId", auth.currentUser?.uid)
            .addSnapshotListener { s, _ -> if (s != null) list = s.documents.sortedByDescending { it.text("code") } }
        onDispose { l.remove() }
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
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("💬", fontSize = 72.sp)
        Text("خدمة العملاء", fontSize = 24.sp, modifier = Modifier.padding(12.dp))
        Big("اتصال: 01008409868") { c.view("tel:01008409868") }
        Big("واتساب: 01008409868") { c.view("https://wa.me/2001008409868") }
        Big("اتصال: 0553839105") { c.view("tel:0553839105") }
    }
}