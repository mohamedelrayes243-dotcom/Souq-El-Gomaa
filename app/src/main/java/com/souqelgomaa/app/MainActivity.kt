@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.ContentScale
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.GoogleAuthProvider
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
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

var Green by mutableStateOf(Color(0xFF0F4D36))
const val SITE = "https://mohamedelrayes243-dotcom.github.io/Sharkia-Shopping/"
const val LOGO = "file:///android_asset/logo.png"
val Deep = Color(0xFF063D2E)
val Gold = Color(0xFFD4A62A)
const val WEB_CLIENT_ID = "541725943499-5srdv2hqg8kp6eo040ra1raa3tuvqc5j.apps.googleusercontent.com"
var dark by mutableStateOf(false)
var sheet by mutableStateOf<String?>(null)
fun addToCart(p: Product) {
    // منتج له أحجام: العميل يختار الحجم الأول
    if ((p.sizes.isNotEmpty() && "#" !in p.id) || (needsOptions(p) && "@" !in p.id)) { sheet = "product:${p.id}"; return }
    Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1); Haptic.success(); FlyHeart.launch(true)
}
fun Context.view(url: String) = runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    .onFailure { toast("مفيش تطبيق يفتح الرابط") }

val db get() = FirebaseFirestore.getInstance()
val auth get() = FirebaseAuth.getInstance()

data class Product(val id: String, val name: String, val image: String, val category: String,
                   val description: String, val price: Double, val sale: Double,
                   val extra: Map<String, String> = emptyMap(),
                   val merchantId: String = "",
                   val offerRate: Double? = null,
                   val unit: String = "",
                   val sizes: List<Pair<Double, Double>> = emptyList(),
                   val createdAt: Long = 0L)
data class Category(val id: String, val name: String, val icon: String, val parent: String, val image: String = "")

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
    val friday = d.num("fridayPrice")
    val sale = if (isFriday() && friday > 0 && friday < price) friday else if (!on) price else if (d.text("discountType") == "fixed") price - v else price * (1 - v / 100)
    val offer = d.num("offerPrice")
    val best = if (offer > 0 && offer < sale) offer else sale
    return Product(d.id, d.text("name"), d.text("imageUrl").ifEmpty { d.text("image") },
        d.text("categoryId"), d.text("description"), price, Math.round(best.coerceIn(0.0, maxOf(price, 0.0)) * 100) / 100.0,
        listOf("categoryName", "brand", "rating", "stock", "specifications", "details", "restaurantId", "section", "merchantName", "recipe", "calories", "protein", "fat", "colors", "clothSizes", "fridayPrice", "variantStock", "isNew", "isBest", "offerPage", "offerPrice", "isTop", "isLow", "isToday", "fridaySection").associateWith { d.text(it) }, d.text("merchantId"),
        d.get("offerRate")?.toString()?.toDoubleOrNull()?.takeIf { d.getTimestamp("offerEndAt")?.toDate()?.after(now) == true },
        d.text("unit"), readSizes(d.get("sizes")),
        (d.get("createdAt") as? com.google.firebase.Timestamp)?.seconds ?: 0L)
}

object Store {
    var products by mutableStateOf(listOf<Product>())
    var categories by mutableStateOf(listOf<Category>())
    var cart by mutableStateOf(mapOf<String, Int>())
    var favs by mutableStateOf(setOf<String>())
    var loaded by mutableStateOf(false)
    private lateinit var prefs: android.content.SharedPreferences

    fun start(c: Context) {
        if (::prefs.isInitialized) return
        prefs = c.applicationContext.getSharedPreferences("souq", Context.MODE_PRIVATE)
        favs = prefs.getStringSet("favs", emptySet())!!.toSet()
        cart = prefs.getString("cart", "")!!.split(";").filter { "=" in it }
            .associate { it.substringBefore("=") to it.substringAfter("=").toInt() }
        db.collection("products").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) products = s.documents.map(::product)
            loaded = true
        }
        Config.start()
        Shops.start()
        watchUser()
        db.collection("categories").whereEqualTo("active", true).addSnapshotListener { s, _ ->
            if (s != null) categories = s.documents.sortedBy { it.num("order") }.map { Category(it.id, it.text("name"), it.text("icon"), it.text("parentId"), it.text("image")) }
        }
    }
    private var reg: com.google.firebase.firestore.ListenerRegistration? = null
    private var okCart = mapOf<String, Int>()
    private var okFavs = setOf<String>()
    private fun userDoc(uid: String) = db.collection("user_data").document(uid)
    private fun persist() = prefs.edit().putString("cart", cart.entries.joinToString(";") { "${it.key}=${it.value}" })
        .putStringSet("favs", favs).apply()

    private fun watchUser() = auth.addAuthStateListener { a ->
        reg?.remove(); reg = null
        val uid = a.currentUser?.uid ?: return@addAuthStateListener
        reg = userDoc(uid).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { d, _ ->
            if (d == null || d.metadata.isFromCache || d.metadata.hasPendingWrites()) return@addSnapshotListener
            val c = (d.get("cart") as? Map<*, *>).orEmpty().entries.associate { "${it.key}" to ((it.value as? Number)?.toInt() ?: 1) }
            val f = (d.get("favs") as? List<*>).orEmpty().filterIsInstance<String>().toSet()
            okCart = c; okFavs = f
            val owner = prefs.getString("owner", "")
            if (owner == uid) { cart = c; favs = f; persist() }
            else {
                // أول مزامنة على الموبايل ده: ندمج سلة الزائر، ومانخلطش حسابين
                cart = if (owner == "") c + cart else c
                favs = if (owner == "") f + favs else f
                prefs.edit().putString("owner", uid).apply()
                persist(); push()
            }
        }
    }

    // الشاشة بتتحدث فوراً، ولو السيرفر رفض لسبب مؤقت نرجّع آخر نسخة مؤكدة
    private fun push() {
        val uid = auth.currentUser?.uid ?: return
        if (prefs.getString("owner", "") != uid) return
        val c = cart; val f = favs
        userDoc(uid).set(mapOf("cart" to c, "favs" to f.toList()))
            .addOnSuccessListener { okCart = c; okFavs = f }
            .addOnFailureListener { e ->
                val denied = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                    com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                if (!denied && auth.currentUser?.uid == uid) { cart = okCart; favs = okFavs; persist(); Haptic.error() }
            }
    }

    fun qty(id: String, n: Int) {
        val product = products.find { it.id == id.substringBefore("@").substringBefore("#") }
        val picked = id.substringAfter("@", "")
        val left = product?.let { if (picked.isEmpty()) null else variantLeft(it, picked) }
        val more = n > (cart[id] ?: 0)
        if (more && left != null && n > left) { Haptic.error(); return }
        if (n > 0) Haptic.tap()
        cart = if (n <= 0) cart - id else if (id in cart || cart.size < 30) cart + (id to minOf(n, 50)) else cart
        persist(); push()
    }
    fun fav(id: String) {
        Haptic.tap()
        if (id !in favs) { FlyHeart.launch(); Sound.play(1320) }
        favs = if (id in favs) favs - id else favs + id
        persist(); push()
    }
    fun lines() = cart.mapNotNull { (key, n) ->
        val base = key.substringBefore("@")
        val picked = key.substringAfter("@", "")
        products.find { it.id == base.substringBefore("#") }?.let { p ->
            (if ("#" in base) sized(p, base.substringAfter("#").toIntOrNull() ?: 0) else p)
                ?.let { (if (picked.isEmpty()) it else it.copy(id = key, name = "${it.name} - $picked")) to n }
        }
    }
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
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(applicationContext).components {
            if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
        }.build())
        if (showLastCrash(this)) return
        initFirebase(this)
        val saved = getSharedPreferences("login", Context.MODE_PRIVATE)
        auth.addAuthStateListener { a ->
            val mail = a.currentUser?.email
            if (mail != null && saved.getBoolean("remember", true))
                saved.edit().putStringSet("accounts", saved.getStringSet("accounts", emptySet()).orEmpty() + mail).apply()
        }
        // لو العميل مش عايز التطبيق يفتكره، بيخرج من الحساب مع الفتحة الجديدة
        if (savedInstanceState == null && !getSharedPreferences("login", Context.MODE_PRIVATE).getBoolean("remember", true)) auth.signOut()
        runCatching { Store.start(this) }.onFailure {
            getSharedPreferences("souq", Context.MODE_PRIVATE).edit().clear().apply()
        }
        runCatching { Prefs.start(this) }
        runCatching { scheduleAlerts(this) }
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            Haptic.view = androidx.compose.ui.platform.LocalView.current
            FlyingHeart(0)
            OrderCinema()
            val colors = if (dark) darkColorScheme(primary = Color(0xFF4FCB9F))
                         else lightColorScheme(primary = Green, onSurface = Color(0xFF111111), onBackground = Color(0xFF111111),
                             secondaryContainer = Color(0xFFEFF1F1), onSecondaryContainer = Color(0xFF111111), surface = Color.White, background = Color(0xFFF7F8F8), surfaceVariant = Color.White, surfaceContainer = Color.White)
            // أيقونات شريط الحالة غامقة فوق الخلفية البيضا
            val statusView = androidx.compose.ui.platform.LocalView.current
            SideEffect { androidx.core.view.WindowCompat.getInsetsController(window, statusView).isAppearanceLightStatusBars = !dark }
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                  Box(Modifier.fillMaxSize()) {
                    var splash by remember { mutableStateOf(true) }
                    var progress by remember { mutableStateOf(0f) }
                    val online = rememberOnline()
                    LaunchedEffect(Unit) {
                        var i = 0
                        while (i < 100) { kotlinx.coroutines.delay(50); if (online.value) progress = ++i / 100f }
                        splash = false
                    }
                    if (splash) Splash(progress, online.value) else App()
                    if (!splash && userRole == "customer" && Config.shows("ai")) AssistantBubble()
                    if (!splash && userRole == "customer" && !isSupport && Config.shows("chat")) SupportBubble()
                  }
                }
            }
        }
    }
}

// الضغط على إشعار الموبايل يفتح المكان بتاعه
private fun openFrom(intent: Intent?) {
    when (val target = intent?.getStringExtra("open")) {
        "support" -> supportOpen = true
        "support_panel" -> supportPanelRequest = true
        "notifications", "messages", "chat" -> {
            sheet = target
            val note = intent.getStringExtra("note")
            if (target != "chat" && note != null) db.collection(target).document(note).update("read", true)
        }
    }
}

@Composable
fun App() {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"
    WatchRole()
    SoundAlerts()
    val panels = listOfNotNull(
        if (userRole == "admin") Triple("admin_panel", "الإدارة", "👑") else null,
        if (isMerchant) when (business) {
            "restaurant" -> Triple("merchant", "مدير المطعم", "🍽️")
            "market" -> Triple("merchant", "مدير السوبر ماركت", "🛒")
            else -> Triple("merchant", "إدارة التاجر", "🏪")
        } else null,
        if (isCourier) Triple("courier", "المندوب", "🛵") else null,
        if (isSupport) Triple("support", "خدمة العملاء", "🎧") else null)
    val tabs = listOf(Triple("home", "الرئيسية", "🏠"), Triple("food", "المطاعم", "🍽️"),
        Triple("all", "المنتجات", "🛍️"), Triple("favs", "المفضلة", "♡"), Triple("cart", "السلة", "🛒")) +
        listOfNotNull(if (userRole == "customer") Triple("orders", "طلباتي", "📦") else null) + panels +
        Triple("settings", "حسابي", "👤")
    val bottom = tabs.filter { it.first != "settings" }.toMutableList().apply { add(indexOfFirst { it.first == "cart" }.coerceAtLeast(0), Triple("friday", "عروض الجمعة", "🔥")) }
    val c = LocalContext.current
    fun go(r: String) {
        if (r.startsWith("http") || r.startsWith("tel:")) c.view(r)
        else if (r in listOf("cart", "favs", "orders", "notifications", "messages", "admin")) sheet = r
        else if (r == "home") { nav.popBackStack("home", false) }
        else nav.navigate(r) { launchSingleTop = true }
    }
    LaunchedEffect(supportPanelRequest, isSupport, userRole) {
        if (supportPanelRequest && (isSupport || userRole == "admin")) {
            kotlinx.coroutines.delay(300)
            supportPanelRequest = false
            go("support")
        }
    }
    // تصغير كل العناصر شوية عشان الشاشة ما تبقاش مليانة
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * (Config.texts["scale"]?.toFloatOrNull() ?: 0.95f), d.fontScale)) {
    Scaffold(modifier = Modifier.trackTap(), 
        topBar = {
            Header(back = if (tabs.none { it.first == route }) ({ nav.popBackStack(); Unit }) else null,
                go = { r -> go(r) },
                route = route)
        },
        bottomBar = {
            NavigationBar(Modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)), containerColor = MaterialTheme.colorScheme.surface) {
                bottom.filter { (it.first == "friday" && Config.shows("tab:friday")) || it in panels || Config.shows("tab:${it.first}") }.forEach { (r, baseLabel, baseIcon) ->
                    val label = Config.t("tab:$r", baseLabel)
                    val custom = Config.texts["icon:tab:$r"].orEmpty()
                    val vector = mapOf("home" to Icons.Filled.Home, "food" to Icons.Filled.List, "all" to Icons.Filled.Menu, "favs" to Icons.Filled.FavoriteBorder,
                        "cart" to Icons.Filled.ShoppingCart, "settings" to Icons.Filled.Person, "orders" to Icons.Filled.DateRange)[r]
                    val count = if (r == "cart") Store.cart.size else if (r == "favs") Store.favs.size else panelCount(r)
                    val on = route == r
                    val root = androidx.compose.ui.platform.LocalView.current
                    val ink = if (on) Color.White else MaterialTheme.colorScheme.onSurface
                    Column(Modifier.weight(1f).onGloballyPositioned {
                        if (r == "favs" || r == "cart") {
                            val screen = IntArray(2).also { a -> root.getLocationOnScreen(a) }
                            val spot = it.positionInWindow() + androidx.compose.ui.geometry.Offset(screen[0] + it.size.width / 2f, screen[1] + it.size.height / 3f)
                            if (r == "cart") FlyHeart.cartTarget = spot else FlyHeart.target = spot
                        }
                    }.padding(horizontal = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) Green else Color.Transparent).clickable { Haptic.tap(); go(r) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        BadgedBox(modifier = Modifier.countBounce(count, on), badge = { if (count > 0) Badge { Text("$count") } }) {
                            if (vector != null && custom.isBlank()) Icon(vector, label, tint = ink) else Text(custom.ifBlank { baseIcon }, fontSize = 22.sp)
                        }
                        Text(label, color = ink, fontSize = 10.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { pad ->
        TagPage.go = { r -> go(r) }
        val popup = sheet
        if (popup != null && (popup.startsWith("product:") || popup in listOf("cart", "notifications", "messages", "chat"))) {
            val p = Store.products.find { it.id == popup.substringAfter(":") }
            val title = when (popup) { "chat" -> "💬 تواصل مع المدير"; "cart" -> "سلة المشتريات"; "notifications" -> "🔔 الإشعارات"; "messages" -> "✉️ الرسائل"; else -> p?.name ?: "" }
            Popup(title, { sheet = null }) {
                when (popup) {
                    "chat" -> SouqChat()
                    "cart" -> Cart({ sheet = null; nav.navigate("all") }) {
                        sheet = null
                        nav.navigate(if (auth.currentUser == null) "me" else "checkout")
                    }
                    "notifications", "messages" -> {
                        Text("مرحبًا ${auth.currentUser?.displayName ?: "بيك"} 👋", Modifier.padding(bottom = 8.dp))
                        if (popup == "notifications" && userRole == "admin") AdminAlerts { sheet = null; go("admin_panel") }
                        if (popup == "notifications" && userRole != "admin") CustomerStrip { sheet = null; go("orders") }
                        val panel = panels.firstOrNull()?.first
                        Inbox(popup, if (popup == "notifications" && panel != null) ({ sheet = null; go(panel) }) else null)
                    }
                    else -> if (p != null) Details(p)
                }
            }
        } else popup?.let { name ->
            FloatPage({ sheet = null }) { max ->
                PopupHeader(when (name) { "favs" -> "المفضلة"; "orders" -> "طلباتي"; else -> "الإدارة" }) { sheet = null }
                Box(Modifier.fillMaxWidth().height(max * 0.95f)) {
                    fun move(r: String) { sheet = null; go(r) }
                    when {
                        name == "favs" -> Favorites({ sheet = "product:$it" }) { sheet = null; nav.navigate("all") }
                        name == "orders" -> Orders { move("all") }
                        else -> Column(Modifier.padding(16.dp)) {
                            Text("الإدارة", fontSize = 22.sp)
                            Big("👑 المدير") { move("admin_panel") }
                            Big("🛍️ التاجر") { move("merchant") }
                            Big("🛵 المندوب") { move("courier") }
                            Big("💬 تواصل مع المدير") { sheet = "chat" }
                        }
                    }
                }
            }
        }
        // لو خرج من حسابه وهو جوه صفحة إدارة يرجع للمتجر
        LaunchedEffect(userRole, isMerchant, isCourier, isSupport) {
            kotlinx.coroutines.delay(1500)
            val current = nav.currentDestination?.route
            if ((current == "admin_panel" && userRole != "admin") ||
                (current == "support" && !isSupport && userRole != "admin")) nav.popBackStack("home", false)
        }
        NavHost(nav, "home", Modifier.padding(pad),
            enterTransition = { fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + slideInVertically { it / 24 } },
            exitTransition = { fadeOut(spring(stiffness = Spring.StiffnessMedium)) }) {
            val open = { id: String -> sheet = "product:$id" }
            composable("home") { Home(open) { go(it) } }
            composable("offer/{n}") { OfferPage(it.arguments?.getString("n").orEmpty(), open) }
            composable("tag/{k}") { entry ->
                val field = if (entry.arguments?.getString("k") == "best") "isBest" else "isNew"
                ProductList(Store.products.filter { it.extra[field] == "true" }, open,
                    header = { Text(if (field == "isBest") "الأكثر مبيعاً" else "وصل حديثاً", Modifier.padding(16.dp), fontSize = 20.sp) })
            }
            composable("friday") { FridayPage(open) }
            composable("cats") {
                var q by remember { mutableStateOf("") }
                val sold = popularity()
                Column {
                SouqSearch(q) { q = it }
                if (q.isNotBlank()) Grid(byDemand(Store.products.filter { inStore(it) && productMatches(q, it) }, sold), open)
                else
                LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Big("🛍️ كل المنتجات") { nav.navigate("all") } }
                    items(Store.categories.filter { it.name.trim() !in listOf("مطاعم", "المطاعم", "سوبر ماركت", "السوبر ماركت") }) { c ->
                        Card(Modifier.padding(6.dp).clickable { nav.navigate("cat/${c.id}") }) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (c.image.isNotEmpty()) AsyncImage(c.image, c.name, Modifier.fillMaxWidth().height(100.dp))
                                else Text(c.icon.ifEmpty { "🛍️" }, style = MaterialTheme.typography.displaySmall)
                                Text(c.name)
                            }
                        }
                    }
                }
                }
            }
            composable("cat/{id}") { e ->
                val id = e.arguments?.getString("id")
                val ids = Store.categories.filter { it.parent == id }.map { it.id } + id
                ProductList(Store.products.filter { it.category in ids }, open)
            }
            composable("all") { ProductList(Store.products.filter(::inStore), open, header = { SectionTitle(Config.t("products", "المنتجات")) }) }
            composable("market") { MarketScreen(open) }
            composable("admin_panel") { AdminScreen() }
            composable("support") { SupportDesk() }
            composable("courier") { CourierScreen() }
            composable("merchant") { MerchantScreen { go("me") } }
            composable("list/{kind}") { e -> QuickList(e.arguments?.getString("kind").orEmpty(), open) }
            composable("password") { PasswordPage() }
            composable("settings") { SouqSettingsPage { go(it) } }
            composable("food") { MarketScreen(open, food = true) }
            composable("notifications") { Inbox("notifications") }
            composable("messages") { Inbox("messages") }
            composable("favs") { Favorites(open) { go("all") } }
            composable("product/{id}") { e ->
                Store.products.find { it.id == e.arguments?.getString("id") }?.let { Details(it) }
            }
            composable("cart") { Cart({ go("all") }) { nav.navigate(if (auth.currentUser == null) "me" else "checkout") } }
            composable("me") { Account({ go("home") }) { sheet = "orders" } }
            composable("checkout") { Checkout { go("home") } }
            composable("orders") { Orders { go("all") } }
        }
    }
    }
}

@Composable
fun Big(text: String, onClick: () -> Unit) =
    Button({ Haptic.tap(); onClick() }, Modifier.fillMaxWidth().padding(6.dp), shape = RoundedCornerShape(50)) { Text(text) }

@Composable
fun Header(back: (() -> Unit)?, go: (String) -> Unit, route: String) {
    val base = listOf(Triple("home", "الرئيسية", "🏠"), Triple("cats", "كل الأقسام", "🗂️"),
        Triple("all", "المنتجات", "🛍️"), Triple("food", "المطاعم", "🍽️"), Triple("orders", "طلباتي", "📦"))
    val strip = base.filter { Config.shows("top:${it.first}") }
        .map { (r, t, i) -> Triple(r, Config.t("top:$r", t), Config.t("icon:top:$r", i)) } +
        Config.links.map { Triple(it["route"].orEmpty(), it["title"].orEmpty(), it["icon"].orEmpty()) }
    val item = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / strip.size.coerceIn(1, 5)).dp
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val uid = user?.uid
    var counts by remember(uid) { mutableStateOf(mapOf<String, Int>()) }
    var latest by remember(uid) { mutableStateOf("") }
    DisposableEffect(uid) {
        val l = if (uid == null) emptyList() else listOf("notifications", "messages").map { n ->
            db.collection(n).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
                if (s != null) counts = counts + (n to s.documents.count { it.getBoolean("read") != true })
                if (s != null && n == "notifications") latest = s.documents.filter { it.getBoolean("read") != true }
                    .maxByOrNull { sentAt(it) }?.let { "${it.text("title")}: ${it.text("body")}" }.orEmpty()
            }
        }
        onDispose { l.forEach { it.remove() } }
    }
    val news = listOf("notifications", "messages").associateWith { kind ->
        broadcasts(kind).count { sentAt(it) > (Seen.at[kind] ?: 0L) }
    }
    val name = user?.displayName.orEmpty().ifBlank { user?.email?.substringBefore("@") ?: "حسابي" }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        TopBar(back, go, route, listOf("notifications", "messages").associateWith { (counts[it] ?: 0) + (news[it] ?: 0) })
    }
}

@Composable
fun Home(open: (String) -> Unit, go: (String) -> Unit) =
    androidx.compose.animation.Crossfade(Store.loaded, animationSpec = androidx.compose.animation.core.tween(500), label = "handoff") {
        if (it) androidx.compose.foundation.layout.Column {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { HomeContent(open, go) }
            AdTicker()
        } else SkeletonHome()
    }

@Composable
private fun HomeContent(open: (String) -> Unit, go: (String) -> Unit) {
    val c = LocalContext.current
    ProductList(Store.products.filter(::inStore).filter { p -> headerQuery.isNotBlank() && productMatches(headerQuery, p) ||
            Store.categories.any { it.id == p.category && headerQuery.isNotBlank() && it.name.contains(headerQuery.trim()) } },
        open, header = { if (headerQuery.isBlank()) SouqSections(open, go) }, search = false, compact = true) {
            var about by remember { mutableStateOf(false) }
            if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("عن المتجر") },
                text = { Text(Config.about) },
                confirmButton = { TextButton({ about = false }) { Text("إغلاق") } })
            if (Config.shows("footer")) Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(MaterialTheme.colorScheme.surface).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Config.t("footerTitle", "🚚 توصيل للمنزل"), color = MaterialTheme.colorScheme.onSurface)
                Text("خدمة العملاء", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, modifier = Modifier.padding(8.dp))
                Big("🎧 خدمة العملاء") { sheet = "chat" }
            Service("🚚", "توصيل للمنزل", "تسوق من مكانك بسهولة") { go("all") }
            Service("🎧", "خدمة العملاء", "كلمنا في الشات") { sheet = "chat" }
                Big("عن المتجر") { about = true }
                Text(Config.t("copyright", "© 2026 سوق الجمعة"), color = MaterialTheme.colorScheme.onSurface)
            }
    }
}

@Composable
fun Inbox(collection: String, openPanel: (() -> Unit)? = null) {
    val uid = auth.currentUser?.uid
    val c = LocalContext.current
    val messages = collection == "messages"
    var own by remember(collection, uid) { mutableStateOf(listOf<DocumentSnapshot>()) }
    var fresh by remember(collection, uid) { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    DisposableEffect(collection, uid, reload) {
        val l = if (uid == null) null else db.collection(collection).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
            if (s != null) {
                own = s.documents
                val unread = s.documents.filter { it.getBoolean("read") != true }
                fresh = fresh + unread.map { it.id }
                // فتح القائمة يعتبرها مقروءة فيختفي العداد الأحمر
                unread.forEach { it.reference.update("read", true) }
            }
        }
        onDispose { l?.remove() }
    }
    val common = broadcasts(collection)
    val newest = common.maxOfOrNull { sentAt(it) } ?: 0L
    LaunchedEffect(newest) { Seen.mark(c, collection, newest) }
    fun remove(d: DocumentSnapshot) {
        if (d.reference.parent.id == "broadcasts") Seen.hide(c, d.id)
        else d.reference.delete().addOnFailureListener { c.toast("تعذر المسح") }
    }
    fun kind(d: DocumentSnapshot): String {
        val about = d.text("title") + d.text("body")
        return if ("طلب" in about || "أوردر" in about) "طلبات" else if ("عرض" in about || "خصم" in about) "عروض" else "أخرى"
    }
    val list = (own + common).sortedByDescending { sentAt(it) }
    if (list.isEmpty()) Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (messages) "📨" else "🔔", fontSize = 56.sp)
        Text("مفيش حاجة لسه", color = Color.Gray)
        YellowButton("تحديث") { reload++ }
    } else Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ fresh = emptySet() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)) {
            Text("✓ تحديد الكل كمقروء", fontWeight = FontWeight.Bold)
        }
        SheetPicker("التصنيف", listOf("طلبات", "عروض", "أخرى"), filter) { filter = it }
        list.filter { filter.isEmpty() || kind(it) == filter }.forEach { d ->
            val time = d.getTimestamp("createdAt")?.toDate()
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22006B4F)), Alignment.Center) {
                        Text(if (messages) "✉️" else when (kind(d)) { "طلبات" -> "🛒"; "عروض" -> "🏷️"; else -> "🏪" }, fontSize = 24.sp)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text((if (d.id in fresh) "🔴 " else "") + d.text("title"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(d.text("body"), fontSize = 14.sp, color = Color.Gray)
                        Text(if (time != null) java.text.SimpleDateFormat("MM/dd | hh:mm a", java.util.Locale("ar", "EG")).format(time)
                            else d.text("date"), fontSize = 14.sp, color = Green)
                        val about = d.text("title") + d.text("body")
                        if (openPanel != null && ("أوردر" in about || "طلب" in about))
                            TextButton(openPanel) { Text("➡️ توجه للإدارة") }
                    }
                    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x22D32F2F)).clickable { remove(d) }.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🗑️"); Text("مسح", color = Color(0xFFD32F2F), fontSize = 14.sp)
                    }
                }
            }
        }
        YellowButton("🗑️ مسح الكل") { list.forEach(::remove) }
    }
}

@Composable
fun Grid(list: List<Product>, open: (String) -> Unit, header: (@Composable () -> Unit)? = null, footer: (@Composable () -> Unit)? = null,
         compact: Boolean = false) {
    if (list.isEmpty() && footer == null) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("مفيش منتجات هنا") }
    else LazyVerticalGrid(GridCells.Adaptive(if (compact) 150.dp else 160.dp), contentPadding = PaddingValues(6.dp)) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (list.isEmpty() && header == null) item(span = { GridItemSpan(maxLineSpan) }) { Text("مفيش منتجات هنا", Modifier.padding(30.dp)) }
        if (compact) items(list, key = { it.id }) { p -> Box(Modifier.padding(3.dp), Alignment.Center) { DealCard(p, open) } }
        else items(list, key = { it.id }) { p ->
            Card(Modifier.padding(5.dp).clickable { open(p.id) }) {
                Box {
                    ProductImage(p.image, p.name, Modifier.fillMaxWidth().height(150.dp))
                    ProductBadges(p, Modifier.align(Alignment.TopEnd))
                    if (p.sale < p.price && p.price > 0)
                        Badge(Modifier.padding(6.dp)) { Text("خصم ${Math.round((1 - p.sale / p.price) * 100)}%") }
                }
                Column(Modifier.padding(8.dp)) {
                    Text(p.name, maxLines = 1)
                    if (p.description.isNotBlank()) Text(p.description, fontSize = 12.sp, color = Color.Gray, maxLines = 2)
                    ShopLine(p)
                    Stars(p.extra["rating"]?.toDoubleOrNull()?.toInt() ?: 0)
                    Text("${p.sale} ج.م" + if (p.unit.isEmpty()) "" else " / ${p.unit}", color = MaterialTheme.colorScheme.primary)
                    Text(if (p.sale < p.price) "${p.price} ج.م" else " ",
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ Store.fav(p.id) }) {
                            Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة", Modifier.favBounce(p.id in Store.favs))
                        }
                        TextButton({ addToCart(p) }) { Text("أضف للسلة") }
                    }
                }
            }
        }
        if (footer != null) item(span = { GridItemSpan(maxLineSpan) }) { footer() }
    }
}

@Composable
fun Popup(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    FloatPage(close) {
        PopupHeader(title, close)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Details(p: Product) {
    val c = LocalContext.current
    val x = p.extra
    val shape = RoundedCornerShape(10.dp)
    ProductImage(p.image, p.name, Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(14.dp)).background(Color.White))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!x["categoryName"].isNullOrBlank()) SuggestionChip({}, { Text("📱 " + x["categoryName"]!!) })
        Spacer(Modifier.width(8.dp))
        ShopLine(p)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${p.sale} ج.م", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Green)
        if (p.sale < p.price && p.price > 0) {
            Text("${p.price} ج.م", color = Color.Gray, textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
            Text("خصم ${Math.round((1 - p.sale / p.price) * 100)}%", Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFD32F2F))
                .padding(horizontal = 12.dp, vertical = 4.dp), color = Color.White, fontSize = 13.sp)
        }
    }
    Stars(x["rating"]?.toDoubleOrNull()?.toInt() ?: 0)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background).padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text("✅ المتاح: ${x["stock"].orEmpty()} ${p.unit}")
        Text("🛡️ " + Config.t("conditionText", "بحالة جديدة"))
    }
    if (!x["recipe"].isNullOrBlank()) Text("🧾 المكونات: ${x["recipe"]}")
    val facts = listOf("🔥 سعرات" to x["calories"], "💪 بروتين (جم)" to x["protein"], "🥑 دهون (جم)" to x["fat"])
        .filter { !it.second.isNullOrBlank() }
    if (facts.isNotEmpty()) Text(facts.joinToString("  •  ") { "${it.first}: ${it.second}" })
    var color by remember(p.id) { mutableStateOf("") }
    var cloth by remember(p.id) { mutableStateOf("") }
    OptionChips("اللون", options(p, "colors"), color) { color = it }
    OptionChips("المقاس", options(p, "clothSizes"), cloth) { cloth = it }
    variantLeft(p, listOf(color, cloth).filter { it.isNotEmpty() }.joinToString(" / "))?.let { Text("المتاح من اختيارك: $it") }
    var size by remember(p.id) { mutableStateOf(0) }
    if (p.sizes.isNotEmpty()) {
        Text("اختار الكمية")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            (0..p.sizes.size).forEach { i ->
                sized(p, i)?.let { s -> FilterChip(size == i, { size = i },
                    { Text("${amount(if (i == 0) 1.0 else p.sizes[i - 1].first)} ${p.unit} — ${s.sale} ج.م") }, Modifier.padding(3.dp)) }
            }
        }
    }
    val chosen = if (p.sizes.isEmpty()) p else sized(p, size) ?: p
    Text(p.description, Modifier.padding(vertical = 8.dp))
    listOf("المواصفات" to x["specifications"], "التفاصيل الفنية" to x["details"]).forEach { (title, body) ->
        if (!body.isNullOrBlank()) Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(12.dp)) { Text(title, fontSize = 18.sp); Text(body) }
        }
    }
    Button({ val o = withOptions(chosen, p, color, cloth); val key = listOf(color, cloth).filter { it.isNotEmpty() }.joinToString(" / ")
            val left = variantLeft(p, key)
            if (o == null) c.toast("اختار اللون والمقاس")
            else if (left != null && (Store.cart[o.id] ?: 0) >= left) c.toast(if (left == 0) "الاختيار ده خلصان" else "المتاح $left بس")
            else addToCart(o) }, Modifier.fillMaxWidth().height(52.dp), shape = shape) {
        Icon(Icons.Filled.ShoppingCart, null); Text("  أضف إلى السلة", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    OutlinedButton({ val o = withOptions(chosen, p, color, cloth); val key = listOf(color, cloth).filter { it.isNotEmpty() }.joinToString(" / ")
            val left = variantLeft(p, key)
            if (o == null) c.toast("اختار اللون والمقاس")
            else if (left != null && (Store.cart[o.id] ?: 0) >= left) c.toast(if (left == 0) "الاختيار ده خلصان" else "المتاح $left بس")
            else addToCart(o) }, Modifier.fillMaxWidth(), shape = shape) { Text("⚡ شراء الآن") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ Store.fav(p.id) }, Modifier.weight(1f), shape = shape) {
            Text(if (p.id in Store.favs) "❤ في المفضلة" else "♡ المفضلة")
        }
        OutlinedButton({
            c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "${p.name} - ${p.sale} ج.م | سوق الجمعة"), "مشاركة"))
        }, Modifier.weight(1f), shape = shape) { Text("↗ مشاركة") }
    }
}

@Composable
fun Cart(browse: () -> Unit = {}, checkout: () -> Unit) {
    val c = LocalContext.current
    var code by remember { mutableStateOf("") }
    val lines = Store.lines()
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (lines.isEmpty()) {
            AsyncImage(Images.emptyCart, null, Modifier.size(130.dp).clip(RoundedCornerShape(20.dp)))
            Text(Config.t("cartEmpty", "السلة فارغة"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Green)
            Text(Config.t("cartEmptySub", "أضف منتجات إلى سلتك الآن وابدأ التسوق"), color = Color.Gray)
            SunButton("تصفح العروض والمنتجات ←", browse)
        }
        lines.forEach { (p, n) ->
            SoftCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductImage(p.image, p.name, Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(p.name, maxLines = 2, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("${p.sale} ج.م", color = Green, fontSize = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ Store.qty(p.id, n - 1) }) { Text("−", fontSize = 20.sp) }
                            Text("$n")
                            TextButton({ Store.qty(p.id, n + 1) }) { Text("+", fontSize = 20.sp) }
                            TextButton({ Store.qty(p.id, 0) }) { Text("حذف", color = Color(0xFFD32F2F)) }
                        }
                    }
                }
            }
        }
        OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), placeholder = { Text("🎟️ أدخل كود الخصم") }, singleLine = true,
            shape = RoundedCornerShape(14.dp), trailingIcon = {
                Button({ Store.applyCoupon(code, c) }, Modifier.padding(end = 6.dp), shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)) { Text("تطبيق") }
            })
        SoftCard {
            SumLine("إجمالي المنتجات بعد عروضها", Store.total())
            if (Store.discount() > 0) SumLine("خصم الكوبون", Store.discount())
            HorizontalDivider()
            SumLine("الإجمالي النهائي", Store.total() - Store.discount(), true)
        }
        YellowButton(if (lines.isEmpty()) "متابعة التسوق" else "متابعة وإتمام الطلب") { if (lines.isEmpty()) browse() else checkout() }
    }
}

@Composable
fun SoftCard(content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }

@Composable
fun SumLine(label: String, value: Double, big: Boolean = false) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1f), fontSize = if (big) 19.sp else 14.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
        color = if (big) Green else MaterialTheme.colorScheme.onSurface)
    Text("${"%.2f".format(value)} ج.م", fontSize = if (big) 19.sp else 14.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal)
}

@Composable
fun YellowButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(50.dp), enabled = enabled, shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD600), contentColor = Color(0xFF10233F))) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }

@Composable
fun Field(value: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })

@Composable
fun Account(guest: () -> Unit, orders: () -> Unit) {
    val c = LocalContext.current
    var user by remember { mutableStateOf(auth.currentUser) }
    val login = remember { c.getSharedPreferences("login", Context.MODE_PRIVATE) }
    var remember_ by remember { mutableStateOf(login.getBoolean("remember", true)) }
    var email by remember { mutableStateOf(login.getString("email", "").orEmpty()) }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun done(t: com.google.android.gms.tasks.Task<com.google.firebase.auth.AuthResult>) {
        busy = false
        if (!t.isSuccessful) return c.toast("تعذر: ${t.exception?.localizedMessage}")
        user = auth.currentUser
        if (register) db.collection("customers").document(user!!.uid).set(mapOf(
            "name" to name.trim(), "phone" to phone.trim(), "email" to email.trim(), "location" to place,
            "createdAt" to FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge())
        c.toast("مرحبًا بك ${name.trim()}")
        guest()
    }
    var show by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (user == null) {
            Column(Modifier.fillMaxWidth().background(Color.White).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.souq_logo), Config.name,
                    Modifier.fillMaxWidth().height(110.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                Text(Config.t("loginSub", "سجّل دخولك للاستمتاع بأفضل العروض والخصومات"), color = Green, fontSize = 13.sp)
            }
            Card(Modifier.fillMaxWidth().padding(horizontal = 14.dp), shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(4.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (register) "إنشاء حساب" else "تسجيل الدخول", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            var accounts by remember { mutableStateOf(login.getStringSet("accounts", emptySet()).orEmpty()) }
            var list by remember { mutableStateOf(false) }
            Box {
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Email, null) },
                    trailingIcon = { if (!register && accounts.isNotEmpty()) TextButton({ list = true }) { Text("▼") } },
                    placeholder = { Text(if (register) "البريد الإلكتروني" else "البريد الإلكتروني أو رقم الموبايل") })
                DropdownMenu(list, { list = false }) {
                    accounts.sorted().forEach { mail ->
                        DropdownMenuItem({ Text("👤 $mail") }, { email = mail; pass = ""; list = false },
                            trailingIcon = { TextButton({ accounts = accounts - mail; login.edit().putStringSet("accounts", accounts).apply() }) { Text("✕") } })
                    }
                }
            }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("كلمة المرور") },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Lock, null) },
                trailingIcon = { TextButton({ show = !show }) { Text(if (show) "إخفاء" else "إظهار") } },
                visualTransformation = if (show) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation())
            if (register) {
                Field(name, "الاسم") { name = it }
                Field(phone, "الموبايل") { phone = it }
                LocationButton(place) { place = it }
            }
            var reset by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(remember_, { remember_ = it; login.edit().putBoolean("remember", it).apply() })
                Text("تذكرني", Modifier.weight(1f))
                TextButton({ reset = true }) { Text("نسيت كلمة المرور؟") }
            }
            if (reset) ResetPassword(email) { reset = false }
            Button({
                login.edit().putBoolean("remember", remember_).putString("email", if (remember_) email.trim() else "").apply()
                if (email.isBlank() || pass.length < 6 || (register && name.length < 2)) c.toast("كمّل البيانات (كلمة المرور 6 على الأقل)")
                else {
                    busy = true
                    val id = email.trim()
                    if (register) auth.createUserWithEmailAndPassword(id, pass).addOnCompleteListener { done(it) }
                    else if ("@" in id) auth.signInWithEmailAndPassword(id, pass).addOnCompleteListener { done(it) }
                    // رقم موبايل: حساب مندوب أو تاجر
                    else auth.signInWithEmailAndPassword(staffEmail("courier", id), pass).addOnCompleteListener { first ->
                        if (first.isSuccessful) done(first)
                        else auth.signInWithEmailAndPassword(staffEmail("merchant", id), pass).addOnCompleteListener { second ->
                            if (second.isSuccessful) done(second)
                            else auth.signInWithEmailAndPassword(staffEmail("support", id), pass).addOnCompleteListener { done(it) }
                        }
                    }
                }
            }, Modifier.fillMaxWidth().height(50.dp), enabled = !busy, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD600), contentColor = Color(0xFF10233F))) {
                Text(if (register) "إنشاء الحساب" else "تسجيل الدخول", fontWeight = FontWeight.Bold)
            }
            TextButton({ register = !register }) { Text(if (register) "عندي حساب بالفعل" else "ليس لديك حساب؟ إنشاء حساب جديد") }
            } }
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("أو المتابعة باستخدام", color = Color.Gray)
                StoreGoogleButton { user = auth.currentUser; guest() }
                OutlinedButton({ c.startActivity(Intent(c, AuthActivity::class.java)) }, Modifier.fillMaxWidth()) {
                    Text("📱 الدخول برقم الموبايل / رمز التحقق")
                }
                TextButton(guest) { Text("المتابعة كزائر") }
            }
        } else {
            Text("مرحبًا ${user?.email}")
            if (userRole == "customer") Button(orders, Modifier.fillMaxWidth()) { Text("طلباتي") }
            OutlinedButton({ auth.signOut(); user = null }, Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
        }
    }
}

@Composable
fun Checkout(done: () -> Unit) {
    val c = LocalContext.current
    var f by remember { mutableStateOf(List(5) { "" }) }
    var location by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var area by remember { mutableStateOf("") }
    var pay by remember { mutableStateOf("استلام نقدي") }
    var proof by remember { mutableStateOf("") }
    val owners = liveDocs("owners") { db.collection("restaurants") }.associate { it.id to it.text("merchantId") }
    fun owner(p: Product) = p.merchantId.ifEmpty { owners[p.extra["restaurantId"]].orEmpty() }
    val fees = liveDocs("fees") { db.collection("settings") }.find { it.id == "fees" }
    val freeOver = Config.texts["freeShipOver"]?.toDoubleOrNull() ?: 0.0
    val delivery = if (freeOver > 0 && Store.total() - Store.discount() >= freeOver) 0.0 else fees?.num("delivery") ?: 0.0
    val pickProof = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching { imageData(c, uri) }.onSuccess { proof = it }.onFailure { c.toast("تعذر قراءة الصورة") }
    }
    val labels = listOf("الاسم", "الموبايل", "المحافظة", "المدينة", "العنوان")
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            Text("بيانات التوصيل", Modifier.padding(bottom = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Green)
            SoftCard {
                labels.forEachIndexed { i, l ->
                    OutlinedTextField(f[i], { v -> f = f.toMutableList().also { it[i] = v } }, Modifier.fillMaxWidth(),
                        placeholder = { Text(l) }, singleLine = i != 4, shape = RoundedCornerShape(14.dp))
                }
                AreaPicker(area) { area = it }
        CheckoutProgress(f.count { it.trim().length >= 2 } + (if (area.isEmpty()) 0 else 1), f.size + 1)
                LocationButton(location) { location = it }
            }
            Text("طريقة الدفع", Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("استلام نقدي", "فودافون كاش / محفظة", "إنستاباي").forEach { m ->
                    FilterChip(pay == m, { pay = m; proof = "" }, { Text(m) }, Modifier.padding(2.dp))
                }
            }
            val target = fees?.text(if (pay == "إنستاباي") "instapay" else "wallet").orEmpty()
            if (pay != "استلام نقدي") {
                Text("حوّل على: ${target.ifEmpty { "غير متاح حاليًا" }}")
                Big(if (proof.isEmpty()) "📷 ارفع صورة التحويل" else "✅ تم اختيار الصورة") { pickProof.launch("image/*") }
            }
            SoftCard {
                SumLine("المنتجات", Store.total() - Store.discount())
                SumLine("التوصيل", delivery)
                HorizontalDivider()
                SumLine("المطلوب", Store.total() - Store.discount() + delivery, true)
            }
            YellowButton("تأكيد الطلب", !busy) {
                val user = auth.currentUser
                val lines = Store.lines()
                val missing = labels.filterIndexed { n, _ -> f[n].trim().length < (if (n == 1) 8 else 2) } +
                    listOfNotNull("المنطقة".takeIf { area.isEmpty() }, "صورة التحويل".takeIf { pay != "استلام نقدي" && proof.isEmpty() })
                val expired = Store.coupon?.getTimestamp("endAt")?.toDate()?.before(java.util.Date()) == true
                val problem = when {
                    user == null -> "سجّل دخول الأول من «حسابي»"
                    lines.isEmpty() -> "السلة فاضية"
                    missing.isNotEmpty() -> "ناقص: " + missing.joinToString("، ")
                    pay != "استلام نقدي" && target.isEmpty() -> "طريقة الدفع دي مش متاحة حالياً"
                    expired -> { Store.coupon = null; "الكوبون انتهت مدته واتشال، راجع الإجمالي" }
                    else -> null
                }
                if (user == null || problem != null) {
                    Haptic.error(); c.toast(problem.orEmpty())
                } else if (orderSending) { c.toast("طلبك لسه بيتبعت، استنى")
                } else if (!c.isOnline()) { Haptic.error(); c.toast("مفيش إنترنت، طلبك ماتبعتش. حاول تاني")
                } else {
                    busy = true
                    sendOrder(mapOf(
                        "code" to "SH${System.currentTimeMillis()}", "userId" to user.uid, "customerEmail" to (user.email ?: ""),
                        "name" to f[0], "phone" to f[1], "governorate" to f[2], "city" to f[3], "address" to f[4], "landmark" to location,
                        "pay" to pay, "transferRef" to proof, "deliveryFee" to delivery,
                        "total" to Store.total() - Store.discount() + delivery, "subtotal" to Store.total(),
                        "coupon" to (if (Store.discount() > 0) Store.coupon?.text("code") else null),
                        "couponDiscount" to Store.discount(),
                        "items" to lines.map { (p, n) -> mapOf("id" to p.id.substringBefore("@").substringBefore("#"), "variant" to p.id.substringAfter("@", ""), "name" to p.name, "price" to p.sale, "qty" to n, "quantity" to n,
                            "merchantId" to owner(p), "offerRate" to p.offerRate) },
                        "date" to java.text.DateFormat.getDateTimeInstance().format(Date()), "status" to "pending", "needsStock" to true,
                        "createdAt" to FieldValue.serverTimestamp()
                    ), area, lines.map { owner(it.first) }.filter { it.isNotEmpty() }.distinct(),
                        { lines.forEach { Store.qty(it.first.id, 0) }; OrderShow.visible = true; Haptic.success(); Store.coupon?.reference?.update("usedCount", com.google.firebase.firestore.FieldValue.increment(1)); Store.coupon = null; c.toast("تم إرسال طلبك"); Store.coupon = null; done() },
                        { busy = false; Haptic.error(); c.toast("تعذر إرسال الطلب") })
                }
            }
        }
    }
}

@Composable
fun Orders(shop: () -> Unit) {
    if (auth.currentUser == null) { Text("سجّل دخول من «حسابي» عشان تشوف طلباتك", Modifier.padding(24.dp)); return }
    var list by remember { mutableStateOf(listOf<DocumentSnapshot>()) }
    var q by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val l = db.collection("orders").whereEqualTo("userId", auth.currentUser?.uid)
            .addSnapshotListener { s, _ -> if (s != null) list = s.documents.sortedByDescending { it.text("code") }; ready = true }
        onDispose { l.remove() }
    }
    if (!ready) { SkeletonList(); return }
    if (list.isEmpty()) Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("📦", fontSize = 56.sp)
        Text("لسه مفيش طلبات", Modifier.padding(12.dp))
        SunButton("اذهب للتسوق ←", shop)
    }
    else LazyColumn {
        item {
            SouqSearch(q, "ابحث برقم الطلب أو المنتج") { q = it }
            Big("➕ إضافة طلب جديد") { shop() }
        }
        items(list.filter { o -> matches(q, o.text("code"), (o.get("items") as? List<*>).orEmpty()
            .filterIsInstance<Map<*, *>>().joinToString(" ") { "${it["name"]}" }) }, key = { it.id }) { o ->
            var show by remember { mutableStateOf(false) }
            val steps = listOf("pending" to "تم الطلب", "confirmed" to "تم التأكيد", "preparing" to "التاجر بيجهزه",
                "ready" to "الأوردر جاهز عند التاجر", "shipped" to "المندوب استلمه وفي الطريق", "delivered" to "تم التسليم")
            val at = steps.indexOfFirst { it.first == o.text("status") }
            val label = if (at >= 0) steps[at].second else if (o.text("status") == "cancelled") "ملغي" else if (o.text("status") == "failed") "تعذر التسليم" else if (o.text("status") == "returned") "مرتجع" else o.text("status")
            Card(Modifier.fillMaxWidth().padding(8.dp).clickable { show = !show }) {
                Column(Modifier.padding(14.dp)) {
                    Text("${o.text("code")} — ${o.text("total")} ج.م")
                    Text("${o.text("date")} | $label")
                    if (o.text("courierName").isNotEmpty()) Text("🛵 المندوب: ${o.text("courierName")} — ${o.text("courierPhone")}")
                    if (at >= 0) LinearProgressIndicator(progress = { (at + 1f) / steps.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (o.text("status") == "delivered") RateOrder(o)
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
    val local = remember { c.assets.list("slides")?.sorted().orEmpty().map { "file:///android_asset/slides/$it" } }
    val slides = Config.slides.ifEmpty { local }
    var i by remember { mutableStateOf(0) }
    LaunchedEffect(slides.size) { while (slides.size > 1) { kotlinx.coroutines.delay(3500); i = (i + 1) % slides.size } }
    Box(Modifier.fillMaxWidth().height(230.dp).padding(6.dp).clip(RoundedCornerShape(20.dp)).background(Deep),
        Alignment.BottomCenter) {
        androidx.compose.animation.Crossfade(i, animationSpec = androidx.compose.animation.core.tween(900), label = "slides") { n ->
            if (slides.isNotEmpty()) AsyncImage(slides[n % slides.size], null,
                Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        Button(shop, Modifier.padding(12.dp)) { Text(Config.t("bannerButton", "التسوق الآن")) }
    }
}

@Composable
fun Updates(go: (String) -> Unit) {
    val uid = auth.currentUser?.uid ?: return
    var counts by remember { mutableStateOf(mapOf<String, Int>()) }
    DisposableEffect(uid) {
        val l = listOf("notifications", "messages").map { n ->
            db.collection(n).whereEqualTo("userId", uid).addSnapshotListener { s, _ ->
                if (s != null) counts = counts + (n to s.documents.count { it.getBoolean("read") != true })
            }
        }
        onDispose { l.forEach { it.remove() } }
    }
    Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("notifications", "🔔 الإشعارات", 0), Triple("messages", "✉️ الرسائل", 0)).forEach { (r, t, _) ->
            Card(Modifier.weight(1f).clickable { go(r) }) { Text("$t (${counts[r] ?: 0} جديد)", Modifier.padding(14.dp)) }
        }
    }
}

@Composable
fun Service(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(6.dp).clickable { onClick() }, shape = RoundedCornerShape(18.dp)) {
        ListItem(leadingContent = { Text(icon, fontSize = 30.sp) }, headlineContent = { Text(title) },
            supportingContent = { Text(sub) })
    }
}

@Composable
fun LightBubble(modifier: Modifier) {
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    Box(modifier.padding(4.dp)
        .absoluteOffset { androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt()) }
        .size(38.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .background(if (dark) Color.White else Color.Black)
        .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); x += drag.x; y += drag.y } }
        .clickable { dark = !dark; Prefs.save() }, Alignment.Center) {
        Text("◐", color = if (dark) Color.Black else Color.White, fontSize = 20.sp)
    }
}

@Composable
fun Food(order: () -> Unit) {
    // نفس شكل ومكان زرار البنر الرئيسي
    Box(Modifier.fillMaxWidth().padding(8.dp).aspectRatio(2.33f).clip(RoundedCornerShape(20.dp)).background(Deep)) {
        AsyncImage(Config.t("foodImage", "file:///android_asset/food.jpg"), "المأكولات", Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 6.dp)) {
            SunButton(Config.t("foodButton", "اذهب الآن").trim().removeSuffix("←").trim() + " ←", order)
        }
    }
}

@Composable
fun StoreGoogleButton(done: () -> Unit) {
    val c = LocalContext.current
    val options = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .apply { if (WEB_CLIENT_ID.isNotEmpty()) requestIdToken(WEB_CLIENT_ID) }.requestEmail().build()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(ApiException::class.java)
            auth.signInWithCredential(GoogleAuthProvider.getCredential(account.idToken, null)).addOnCompleteListener { t ->
                val u = auth.currentUser
                if (t.isSuccessful && u != null) {
                    db.collection("customers").document(u.uid).set(mapOf("name" to (u.displayName ?: ""),
                        "email" to (u.email ?: "")), com.google.firebase.firestore.SetOptions.merge())
                    c.toast("مرحبًا بك ${u.displayName ?: ""}")
                    done()
                } else c.toast("تعذر الدخول: ${t.exception?.localizedMessage}")
            }
        } catch (e: ApiException) {
            c.toast("تعذر الدخول بجوجل (كود ${e.statusCode})")
        }
    }
    OutlinedButton({
        if (WEB_CLIENT_ID.isEmpty()) c.toast("دخول جوجل لسه محتاج ملف google-services.json الصح")
        else {
            val client = GoogleSignIn.getClient(c, options)
            client.signOut().addOnCompleteListener { launcher.launch(client.signInIntent) }
        }
    }, Modifier.fillMaxWidth()) { Text("G  التسجيل بحساب Google") }
}
// لو التطبيق قفل، المرة الجاية يعرض السبب بدل ما يقفل تاني
private fun showLastCrash(activity: ComponentActivity): Boolean {
    val saved = activity.getSharedPreferences("crash", Context.MODE_PRIVATE)
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        saved.edit().putString("trace", android.util.Log.getStackTraceString(error).take(6000)).commit()
        previous?.uncaughtException(thread, error)
    }
    val trace = saved.getString("trace", null) ?: return false
    val text = android.widget.TextView(activity).apply {
        this.text = trace
        setTextIsSelectable(true)
        setPadding(30, 30, 30, 30)
    }
    val retry = android.widget.Button(activity).apply {
        this.text = "انسخ الخطأ وجرّب تاني"
        setOnClickListener {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("crash", trace))
            saved.edit().remove("trace").commit()
            activity.recreate()
        }
    }
    val box = android.widget.LinearLayout(activity).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        fitsSystemWindows = true
        addView(retry)
        addView(android.widget.ScrollView(activity).apply { addView(text) })
    }
    activity.setContentView(box)
    return true
}