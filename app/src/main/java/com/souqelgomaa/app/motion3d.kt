package com.souqelgomaa.app

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

// ١٠ حركات مختلفة، كل رقم بنر ليه حركته
fun Modifier.motion3d(n: Int): Modifier = composed {
    val t by rememberInfiniteTransition(label = "3d").animateFloat(-1f, 1f,
        infiniteRepeatable(tween(1800 + n * 120, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t")
    graphicsLayer {
        cameraDistance = 10f * density
        when (n % 10) {
            1 -> rotationY = t * 16f                                        // تمايل يمين وشمال
            2 -> rotationX = t * 14f                                        // تمايل فوق وتحت
            3 -> { scaleX = 0.96f + t * 0.05f; scaleY = scaleX }            // نبض
            4 -> translationY = t * 12f * density                           // طفو
            5 -> rotationZ = t * 5f                                         // مرجيحة
            6 -> { rotationY = t * 14f; rotationX = -t * 10f }              // ميل قطري
            7 -> { rotationY = t * 35f; scaleX = 0.92f; scaleY = 0.92f }    // لفة واسعة
            8 -> { translationY = t * 8f * density; rotationZ = t * 3f }    // طيران
            9 -> { rotationX = t * 10f; scaleX = 0.97f - t * 0.03f }        // انحناء
            else -> { rotationY = t * 10f; scaleY = 0.96f + t * 0.04f }     // نبض مع تمايل
        }
    }
}
