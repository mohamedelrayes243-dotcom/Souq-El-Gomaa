@file:Suppress("DEPRECATION", "MissingPermission")
package com.souqelgomaa.app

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
        val providers = lm.getProviders(true).filter { it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER }
        if (providers.isEmpty()) return c.toast("شغّل الموقع (GPS) وجرّب تاني")
        val last = providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        // آخر موقع معروف بيتسجل على طول، ولو قديم بيتحدث أول ما يوصل الجديد
        if (last != null) send(last) else c.toast("جاري تحديد موقعك...")
        if (last == null || System.currentTimeMillis() - last.time > 120000) providers.forEach {
            lm.requestSingleUpdate(it, object : LocationListener {
                override fun onLocationChanged(location: Location) { send(location) }
                override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }, Looper.getMainLooper())
        }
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
        Modifier.fillMaxWidth()) { Text(if (value.isEmpty()) "📍 تحديد موقعي (اختياري)" else "✅ تم تحديد الموقع") }
}

@Composable
fun VoiceButton(onText: (String) -> Unit) {
    val c = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    IconButton({
        try {
            launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG"))
        } catch (e: Exception) {
            c.toast("البحث الصوتي مش مدعوم على الموبايل ده")
        }
    }) { MicIcon() }
}

private fun answer(q: String): Pair<String, List<Product>> {
    val found = Store.products.filter { p -> q.split(" ").any { it.length > 2 && p.name.contains(it, true) } }
    return when {
        "عرض" in q || "عروض" in q || "خصم" in q -> "دي العروض المتاحة:" to Store.products.filter { it.sale < it.price }
        "رخيص" in q || "أرخص" in q || "ارخص" in q -> "أرخص المنتجات:" to Store.products.sortedBy { it.sale }.take(5)
        "طلب" in q -> "تقدر تتابع طلباتك من «طلباتي» في الشريط اللي فوق." to emptyList()
        "توصيل" in q || "شحن" in q -> "بنوصل للمنزل. حدد موقعك وانت بتأكد الطلب." to emptyList()
        "خدمة" in q || "رقم" in q || "تواصل" in q -> "خدمة العملاء: 01008409868 أو 0553839105" to emptyList()
        found.isNotEmpty() -> "لقيتلك:" to found.take(5)
        else -> "اسألني عن منتج بالاسم، أو العروض، أو الأرخص، أو التوصيل." to emptyList()
    }
}

@Composable
fun Assistant() {
    var q by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("أهلاً بيك 👋 أنا مساعد سوق الجمعة، تدور على إيه؟" to emptyList<Product>()) }
    Text(reply.first, Modifier.padding(bottom = 8.dp))
    reply.second.forEach { p ->
        TextButton({ sheet = "product:${p.id}" }) { Text("${p.name} — ${p.sale} ج.م") }
    }
    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("اكتب أو اتكلم") },
        trailingIcon = { VoiceButton { q = it; reply = answer(it) } })
    Button({ if (q.isNotBlank()) reply = answer(q.trim()) }, Modifier.fillMaxWidth()) { Text("اسأل") }
}