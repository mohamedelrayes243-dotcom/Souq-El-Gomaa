package com.souqelgomaa.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

object OrderShow { var visible by mutableStateOf(false) }

@Composable
fun CheckoutProgress(done: Int, total: Int) {
    val p by animateFloatAsState(done.toFloat() / total, spring(stiffness = Spring.StiffnessLow), label = "data")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (done >= total) "✅ بياناتك كاملة، أكد الطلب" else "📝 استكمال البيانات: $done من $total")
        LinearProgressIndicator({ p }, Modifier.fillMaxWidth().height(8.dp), color = Green)
    }
}

// بيظهر بعد ما الطلب يتسجل فعلاً: تسجيل ← تجهيز ← في الطريق
@Composable
fun OrderCinema() {
    if (!OrderShow.visible) return
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(4200, easing = LinearEasing)) }
    val step = (t.value * 3).toInt().coerceAtMost(2)
    LaunchedEffect(step) { Haptic.success() }
    Dialog(onDismissRequest = { OrderShow.visible = false }) {
        Surface(shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(listOf("✅", "📦", "🎉")[step], fontSize = 64.sp)
                Text(listOf("طلبك اتسجل", "هنجهز طلبك", "وهيجيلك لحد البيت")[step], fontSize = 22.sp)
                Box(Modifier.fillMaxWidth().height(50.dp)) {
                    // العربية بتمشي ناحية البيت (من اليمين للشمال)
                    Text("🏠", Modifier.align(Alignment.CenterEnd), fontSize = 30.sp)
                    Text("🚚", Modifier.align(BiasAlignment(-0.8f + 1.5f * t.value, 0f)), fontSize = 34.sp)
                }
                LinearProgressIndicator({ t.value }, Modifier.fillMaxWidth(), color = Green)
                Button({ OrderShow.visible = false }, Modifier.fillMaxWidth()) { Text("تمام") }
            }
        }
    }
}
