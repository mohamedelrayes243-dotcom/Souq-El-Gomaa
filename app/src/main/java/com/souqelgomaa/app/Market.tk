@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.souqelgomaa.app

import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val MARKET_SECTIONS = listOf("بقالة", "ألبان وجبن", "مشروبات", "خضار وفاكهة", "لحوم ودواجن", "مجمدات", "مخبوزات",
    "حلويات وسناكس", "زيوت وسمن", "أرز ومكرونة", "معلبات", "شاي وقهوة", "منظفات", "عناية شخصية", "مستلزمات أطفال", "أدوات منزلية", "أخرى")

@Composable
fun MarketScreen(open: (String) -> Unit) {
    val markets = liveDocs("markets") { db.collection("restaurants").whereEqualTo("active", true) }.filter { it.text("type") == "market" }
    var chosen by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf("") }
    val current = markets.find { it.id == chosen }
    if (current == null) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(if (markets.isEmpty()) "لسه مفيش سوبر ماركت" else "اختار السوبر ماركت", fontSize = 20.sp) }
        items(markets, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth().clickable { chosen = m.id; section = "" }) {
                if (m.text("image").isNotEmpty()) AsyncImage(m.text("image"), null, Modifier.fillMaxWidth().height(120.dp), contentScale = ContentScale.Crop)
                Text("🛒 ${m.text("name")}", Modifier.padding(12.dp), fontSize = 18.sp)
                Text(m.text("address"), Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            }
        }
    } else {
        val items = Store.products.filter { it.extra["restaurantId"] == current.id }
        Column {
            TextButton({ chosen = "" }) { Text("➡️ ${current.text("name")}") }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                (listOf("") + MARKET_SECTIONS).forEach { s -> FilterChip(section == s, { section = s }, { Text(s.ifEmpty { "الكل" }) }, Modifier.padding(3.dp)) }
            }
            key(current.id, section) { ProductList(items.filter { section.isEmpty() || it.extra["section"] == section }, open) }
        }
    }
}