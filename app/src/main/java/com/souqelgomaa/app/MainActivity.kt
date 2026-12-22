@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
    fun total() = lines().sumOf { it.first.sale * it.second }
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
        Session.start()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF4FCB9F))
                         else lightColorScheme(primary = Green, secondary = Color(0xFF07845F),
                             secondaryContainer = Color(0xFFD7F0E6), surfaceVariant = Color(0xFFF3F6F4))
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Root() }
            }
        }
    }
}

@Composable
fun App() {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"
    val tabs = listOf(Triple("home", "الرئيسية", Icons.Filled.Home), Triple("cats", "الأقسام", Icons.Filled.Menu),
        Triple("favs", "المفضلة", Icons.Filled.Favorite), Triple("cart", "السلة", Icons.Filled.ShoppingCart),
        Triple("me", "حسابي", Icons.Filled.Person))
    fun go(r: String) = nav.navigate(r) {
        popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true
    }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("🐎 سوق الجمعة") },
                actions = {
                    if (Session.role != "customer") IconButton({ nav.navigate("work") }) { Icon(Icons.Filled.Build, "لوحة العمل") }
                    SettingsButton()
                },
                navigationIcon = {
                    if (tabs.none { it.first == route }) IconButton({ nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                })
        },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (r, label, icon) ->
                    val count = if (r == "cart") Store.cart.size else if (r == "favs") Store.favs.size else 0
                    NavigationBarItem(selected = route == r, onClick = { go(r) }, label = { Text(label) },
                        icon = { BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) { Icon(icon, label) } })
                }
            }
        }
    ) { pad ->
        NavHost(nav, "home", Modifier.padding(pad)) {
            val open = { id: String -> nav.navigate("product/$id") }
            composable("home") { Landing { nav.navigate("shop") } }
            composable("shop") { Home(open) }
            composable("cats") {
                LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(8.dp)) {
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
            composable("favs") { Grid(Store.products.filter { it.id in Store.favs }, open) }
            composable("product/{id}") { e ->
                Store.products.find { it.id == e.arguments?.getString("id") }?.let { Details(it) }
            }
            composable("cart") { Cart { nav.navigate(if (auth.currentUser == null) "me" else "checkout") } }
            composable("me") { Account { nav.navigate("orders") } }
            composable("checkout") { Checkout { go("home") } }
            composable("orders") { Orders() }
            composable("notes") { Notes() }
            composable("work") { Work() }
        }
    }
}

@Composable
fun Home(open: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Column {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(10.dp), singleLine = true,
            placeholder = { Text("ابحث عن منتج") }, leadingIcon = { Icon(Icons.Filled.Search, null) })
        Grid(Store.products.filter { it.name.contains(q.trim(), true) }, open)
    }
}

@Composable
fun Grid(list: List<Product>, open: (String) -> Unit) {
    if (list.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("مفيش منتجات هنا") }
    else LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(6.dp)) {
        items(list, key = { it.id }) { p ->
            Card(Modifier.padding(5.dp).clickable { open(p.id) }) {
                AsyncImage(p.image, p.name, Modifier.fillMaxWidth().height(150.dp))
                Column(Modifier.padding(8.dp)) {
                    Text(p.name, maxLines = 1)
                    Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ Store.fav(p.id) }) {
                            Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة")
                        }
                        TextButton({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1) }) { Text("أضف للسلة") }
                    }
                }
            }
        }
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
fun Cart(checkout: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        items(Store.lines()) { (p, n) ->
            ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("${p.sale} ج.م") },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ Store.qty(p.id, n - 1) }) { Text("−") }
                        Text("$n")
                        TextButton({ Store.qty(p.id, n + 1) }) { Text("+") }
                    }
                })
        }
        item {
            if (Store.lines().isEmpty()) Text("السلة فاضية")
            else {
                Text("الإجمالي: ${"%.2f".format(Store.total())} ج.م")
                Button(checkout, Modifier.fillMaxWidth()) { Text("إتمام الطلب") }
            }
        }
    }
}

@Composable
fun Field(value: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })

@Composable
fun Account(orders: () -> Unit) {
    val c = LocalContext.current
    var user by remember { mutableStateOf(auth.currentUser) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    fun done(ok: Boolean) { if (ok) { user = auth.currentUser; c.toast("مرحبًا بك") } else c.toast("راجع البيانات والإنترنت") }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (user == null) {
            GoogleButton { done(it) }
            Field(email, "البريد الإلكتروني") { email = it }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            fun ready() = email.isNotBlank() && pass.length >= 6
            Button({ if (ready()) auth.signInWithEmailAndPassword(email.trim(), pass).addOnCompleteListener { done(it.isSuccessful) } },
                Modifier.fillMaxWidth()) { Text("تسجيل الدخول") }
            OutlinedButton({ if (ready()) auth.createUserWithEmailAndPassword(email.trim(), pass).addOnCompleteListener { done(it.isSuccessful) } },
                Modifier.fillMaxWidth()) { Text("إنشاء حساب") }
        } else {
            Text("مرحبًا ${user?.email}")
            Button(orders, Modifier.fillMaxWidth()) { Text("طلباتي") }
            OutlinedButton({ auth.signOut(); user = null }, Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
        }
    }
}

@Composable
fun Checkout(done: () -> Unit) {
    val c = LocalContext.current
    var f by remember { mutableStateOf(List(5) { "" }) }
    var busy by remember { mutableStateOf(false) }
    val labels = listOf("الاسم", "الموبايل", "المحافظة", "المدينة", "العنوان")
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            labels.forEachIndexed { i, l -> Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } } }
            Button({
                val user = auth.currentUser
                val lines = Store.lines()
                if (user == null || lines.isEmpty() || f[0].length < 2 || f[1].length < 8 || f[3].length < 2 || f[4].length < 5) {
                    c.toast("كمّل البيانات")
                } else {
                    busy = true
                    db.collection("orders").add(mapOf(
                        "code" to "SH${System.currentTimeMillis()}", "userId" to user.uid, "customerEmail" to (user.email ?: ""),
                        "name" to f[0], "phone" to f[1], "governorate" to f[2], "city" to f[3], "address" to f[4],
                        "pay" to "الدفع عند الاستلام", "total" to Store.total(), "subtotal" to Store.total(),
                        "items" to lines.map { (p, n) -> mapOf("id" to p.id, "name" to p.name, "price" to p.sale, "qty" to n, "quantity" to n) },
                        "date" to java.text.DateFormat.getDateTimeInstance().format(Date()), "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp()
                    )).addOnSuccessListener { lines.forEach { Store.qty(it.first.id, 0) }; notify("admin", "طلب جديد من ${f[0]}"); c.toast("تم إرسال طلبك"); done() }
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
            ListItem(headlineContent = { Text("${o.text("code")} — ${o.text("total")} ج.م") },
                supportingContent = { Text("${o.text("date")} | ${ar(o.text("status"))}") })
        }
    }
}

                   Text("${p.sale} ج.م", color = MaterialTheme.colorScheme.primary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ Store.fav(p.id) }) {
                            Icon(if (p.id in Store.favs) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة")
                        }
                        TextButton({ Store.qty(p.id, (Store.cart[p.id] ?: 0) + 1) }) { Text("أضف للسلة") }
                    }
                }
            }
        }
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
fun Cart(checkout: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        items(Store.lines()) { (p, n) ->
            ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("${p.sale} ج.م") },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ Store.qty(p.id, n - 1) }) { Text("−") }
                        Text("$n")
                        TextButton({ Store.qty(p.id, n + 1) }) { Text("+") }
                    }
                })
        }
        item {
            if (Store.lines().isEmpty()) Text("السلة فاضية")
            else {
                Text("الإجمالي: ${"%.2f".format(Store.total())} ج.م")
                Button(checkout, Modifier.fillMaxWidth()) { Text("إتمام الطلب") }
            }
        }
    }
}

@Composable
fun Field(value: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) })

@Composable
fun Account(orders: () -> Unit) {
    val c = LocalContext.current
    var user by remember { mutableStateOf(auth.currentUser) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    fun done(ok: Boolean) { if (ok) { user = auth.currentUser; c.toast("مرحبًا بك") } else c.toast("راجع البيانات والإنترنت") }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (user == null) {
            Field(email, "البريد الإلكتروني") { email = it }
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("كلمة المرور") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            fun ready() = email.isNotBlank() && pass.length >= 6
            Button({ if (ready()) auth.signInWithEmailAndPassword(email.trim(), pass).addOnCompleteListener { done(it.isSuccessful) } },
                Modifier.fillMaxWidth()) { Text("تسجيل الدخول") }
            OutlinedButton({ if (ready()) auth.createUserWithEmailAndPassword(email.trim(), pass).addOnCompleteListener { done(it.isSuccessful) } },
                Modifier.fillMaxWidth()) { Text("إنشاء حساب") }
        } else {
            Text("مرحبًا ${user?.email}")
            Button(orders, Modifier.fillMaxWidth()) { Text("طلباتي") }
            OutlinedButton({ auth.signOut(); user = null }, Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
        }
    }
}

@Composable
fun Checkout(done: () -> Unit) {
    val c = LocalContext.current
    var f by remember { mutableStateOf(List(5) { "" }) }
    var busy by remember { mutableStateOf(false) }
    val labels = listOf("الاسم", "الموبايل", "المحافظة", "المدينة", "العنوان")
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            labels.forEachIndexed { i, l -> Field(f[i], l) { v -> f = f.toMutableList().also { it[i] = v } } }
            Button({
                val user = auth.currentUser
                val lines = Store.lines()
                if (user == null || lines.isEmpty() || f[0].length < 2 || f[1].length < 8 || f[3].length < 2 || f[4].length < 5) {
                    c.toast("كمّل البيانات")
                } else {
                    busy = true
                    db.collection("orders").add(mapOf(
                        "code" to "SH${System.currentTimeMillis()}", "userId" to user.uid, "customerEmail" to (user.email ?: ""),
                        "name" to f[0], "phone" to f[1], "governorate" to f[2], "city" to f[3], "address" to f[4],
                        "pay" to "الدفع عند الاستلام", "total" to Store.total(), "subtotal" to Store.total(),
                        "items" to lines.map { (p, n) -> mapOf("id" to p.id, "name" to p.name, "price" to p.sale, "qty" to n, "quantity" to n) },
                        "date" to java.text.DateFormat.getDateTimeInstance().format(Date()), "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp()
                    )).addOnSuccessListener { lines.forEach { Store.qty(it.first.id, 0) }; notify("admin", "طلب جديد من ${f[0]}"); c.toast("تم إرسال طلبك"); done() }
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
            ListItem(headlineContent = { Text("${o.text("code")} — ${o.text("total")} ج.م") },
                supportingContent = { Text("${o.text("date")} | ${ar(o.text("status"))}") })
        }
    }
}

