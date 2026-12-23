@file:Suppress("DEPRECATION", "MissingPermission")
package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private fun locate(c: Context, result: (String) -> Unit) {
    val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    fun send(l: Location) = result("https://maps.google.com/?q=${l.latitude},${l.longitude}")
    try {
        val provider = lm.getProviders(true).let { p ->
            if (LocationManager.NETWORK_PROVIDER in p) LocationManager.NETWORK_PROVIDER
            else if (LocationManager.GPS_PROVIDER in p) LocationManager.GPS_PROVIDER else null
        } ?: return c.toast("شغّل الموقع (GPS) وجرّب تاني")
        val last = lm.getLastKnownLocation(provider)
        if (last != null && System.currentTimeMillis() - last.time < 120000) return send(last)
        c.toast("جاري تحديد موقعك...")
        lm.requestSingleUpdate(provider, object : LocationListener {
            override fun onLocationChanged(location: Location) { send(location) }
            override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }, Looper.getMainLooper())
    } catch (e: SecurityException) {
        c.toast("اسمح للتطبيق يستخدم الموقع")
    }
}

@Composable
fun LocationButton(value: String, onValue: (String) -> Unit) {
    val c = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locate(c, onValue) else c.toast("من غير إذن الموقع اكتب العنوان بإيدك")
    }
    OutlinedButton({ ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
        Modifier.fillMaxWidth()) { Text(if (value.isEmpty()) "📍 تحديد موقعي" else "✅ تم تحديد الموقع") }
}

@Composable
fun VoiceButton(onText: (String) -> Unit) {
    val c = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    FilledTonalButton(contentPadding = PaddingValues(horizontal = 10.dp), onClick = {
        try {
            launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG"))
        } catch (e: Exception) {
            c.toast("البحث الصوتي مش مدعوم على الموبايل ده")
        }
    }) { Text("🎤 صوت", fontSize = 12.sp) }
}

private fun answer(q: String): Pair<String, List<Product>> {
    val found = Store.products.filter { p -> q.split(" ").any { it.length > 2 && p.name.contains(it, true) } }
    return when {
        "عرض" in q || "عروض" in q || "خصم" in q -> "دي العروض المتاحة:" to Store.products.filter { it.sale < it.price }
        "رخيص" in q || "أرخص" in q || "ارخص" in q -> "أرخص المنتجات:" to Store.products.sortedBy { it.sale }.take(5)
        "طلب" in q -> "تقدر تتابع طلباتك من «طلباتي» في الشريط اللي فوق." to emptyList()
        "توصيل" in q || "شحن" in q -> "بنوصل للمنزل. حدد موقعك وانت بتأكد الطلب." to emptyList()
        "خدمة" in q || "رقم" in q || "تواصل" in q -> "خدمة العملاء: ${Config.phone} أو ${Config.landline}" to emptyList()
        found.isNotEmpty() -> "لقيتلك:" to found.take(5)
        else -> "اسألني عن منتج بالاسم، أو العروض، أو الأرخص، أو التوصيل." to emptyList()
    }
}

// المساعد داخل النافذة المنبثقة
@Composable
fun Assistant() {
    var q by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Pair<String, List<Product>>?>(null) }
    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("اكتب رسالتك") })
    TextButton({ if (q.isNotBlank()) result = answer(q.trim()) }) { Text("إرسال") }
    result?.let { (reply, found) ->
        Text(reply)
        found.forEach { p -> TextButton({ sheet = "product:${p.id}" }) { Text("${p.name} — ${p.sale} ج.م") } }
    }
}

// زر عائم زي ماسنجر: يتسحب، والضغط عليه يفتح شات صغير
@Composable
fun AssistantBubble() {
    var open by remember { mutableStateOf(false) }
    var x by remember { mutableStateOf(0f) }
    var y by remember { mutableStateOf(0f) }
    var q by remember { mutableStateOf("") }
    var chat by remember { mutableStateOf(listOf(Triple(false, "مرحبًا 👋 أنا مساعد سوق الجمعة، تدور على إيه؟", emptyList<Product>()))) }
    fun ask(text: String) {
        if (text.isBlank()) return
        val (reply, found) = answer(text.trim())
        chat = chat + Triple(true, text.trim(), emptyList<Product>()) + Triple(false, reply, found)
        q = ""
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.CenterEnd).padding(8.dp)
            .absoluteOffset { IntOffset(x.toInt(), y.toInt()) }
            .size(54.dp).clip(CircleShape).background(Color(0xFF0084FF))
            .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); x += drag.x; y += drag.y } }
            .clickable { open = !open }, Alignment.Center) { Text("🤖", fontSize = 26.sp) }
        if (open) Card(Modifier.align(Alignment.BottomEnd).imePadding().padding(start = 12.dp, end = 12.dp, bottom = 96.dp)
            .width(290.dp).height(390.dp), shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF0084FF)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("مساعد المتجر", Modifier.weight(1f), color = Color.White)
                TextButton({ open = false }) { Text("✕", color = Color.White) }
            }
            val state = rememberLazyListState()
            LaunchedEffect(chat.size) { state.animateScrollToItem(chat.lastIndex) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(8.dp), state = state,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(chat) { (mine, text, products) ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.Start else Alignment.End) {
                        Text(text, Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (mine) Color(0xFF0084FF) else MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                            color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface)
                        products.forEach { p -> TextButton({ open = false; sheet = "product:${p.id}" }) { Text("${p.name} — ${p.sale} ج.م") } }
                    }
                }
            }
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("اكتب رسالتك") })
                VoiceButton { ask(it) }
                TextButton({ ask(q) }) { Text("➤", fontSize = 20.sp) }
            }
        }
    }
}