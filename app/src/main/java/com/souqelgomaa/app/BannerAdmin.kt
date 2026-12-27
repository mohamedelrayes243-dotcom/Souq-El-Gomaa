package com.souqelgomaa.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.*

@Composable
fun BannerAdmin(auth: FirebaseAuth, db: FirebaseFirestore) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var hours by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun save(data: Map<String, Any>) {
        db.collection("settings").document("store").set(data, SetOptions.merge())
            .addOnSuccessListener { c.toast("اتحفظ") }.addOnFailureListener { c.toast("تعذر الحفظ: ${it.message}") }
    }
    fun until() = hours.toDoubleOrNull()?.let { (System.currentTimeMillis() + it * 3600000).toLong().toString() }.orEmpty()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) auth.currentUser?.getIdToken(false)?.addOnSuccessListener { t ->
            busy = true
            scope.launch {
                try {
                    val url = withContext(Dispatchers.IO) {
                        upload(c.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, c.contentResolver.getType(uri) ?: "image/jpeg", t.token!!)
                    }
                    save(mapOf("slides" to Config.slides + url, "texts" to mapOf("end|$url" to until())))
                } catch (e: Exception) { c.toast("تعذر الرفع: ${e.message}") }
                busy = false
            }
        }
    }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(hours, "مدة العرض بالساعات (فاضي = دايمًا)") { hours = it }
        Big(if (busy) "جاري الرفع..." else "➕ إضافة صورة عرض") { if (!busy) pick.launch("image/*") }
        Config.slides.forEach { url ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    AsyncImage(url, null, Modifier.fillMaxWidth().aspectRatio(2.33f), contentScale = ContentScale.Crop)
                    val end = Config.texts["end|$url"]?.toLongOrNull()
                    Text(if (end == null) "المدة: دايمًا" else "باقي ${maxOf(0L, (end - System.currentTimeMillis()) / 60000)} دقيقة")
                    TextButton({ save(mapOf("texts" to mapOf("end|$url" to until()))) }) { Text("⏱ طبّق المدة المكتوبة فوق") }
                    val link = Config.texts["link|$url"].orEmpty().ifEmpty { "all" }
                    var find by remember { mutableStateOf("") }
                    val product = Store.products.find { "product/${it.id}" == link }
                    val category = Store.categories.find { "cat/${it.id}" == link }
                    Text("لما العميل يضغط يفتح: " + (product?.name ?: category?.name ?: mapOf("all" to "كل المنتجات", "list/offers" to "العروض",
                        "food" to "المطاعم", "market" to "السوبر ماركت")[link] ?: link))
                    fun choose(v: String) = save(mapOf("texts" to mapOf("link|$url" to v)))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        (listOf("all" to "كل المنتجات", "list/offers" to "العروض", "food" to "المطاعم", "market" to "السوبر ماركت") +
                            Store.categories.map { "cat/${it.id}" to "قسم ${it.name}" }).forEach { (v, l) ->
                            FilterChip(link == v, { choose(v) }, { Text(l) }, Modifier.padding(2.dp))
                        }
                    }
                    Field(find, "أو اكتب اسم منتج") { find = it }
                    if (find.isNotBlank()) Store.products.filter { matches(find, it.name) }.take(5).forEach { p ->
                        TextButton({ choose("product/${p.id}"); find = "" }) { Text(p.name) }
                    }
                    TextButton({ save(mapOf("slides" to Config.slides - url)) }) { Text("🗑️ حذف الصورة") }
                }
            }
        }
        Row { Text("زرار العرض على البنر", Modifier.weight(1f))
            Switch(Config.shows("heroButton"), { save(mapOf("hidden" to if (it) Config.hidden - "heroButton" else Config.hidden + "heroButton")) }) }
    }
}