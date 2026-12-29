package com.souqelgomaa.app

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

// اهتزاز خفيف بيحترم إعدادات الموبايل ومش محتاج صلاحية
object Haptic {
    var view: View? = null
    private fun run(type: Int) { view?.performHapticFeedback(type) }
    fun tap() = run(HapticFeedbackConstants.KEYBOARD_TAP)
    fun success() = run(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK)
    fun error() = run(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
}

// الكارت بيصغر سِنة وهو مضغوط
fun Modifier.pressScale(): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (down) 0.96f else 1f, spring(0.7f, Spring.StiffnessMediumLow), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            down = true
            waitForUpOrCancellation()
            down = false
        }
    }
}

// نطة القلب عند الإضافة للمفضلة
fun Modifier.favBounce(on: Boolean): Modifier = composed {
    val s by animateFloatAsState(if (on) 1.2f else 1f, spring(0.45f, Spring.StiffnessMedium), label = "fav")
    graphicsLayer { scaleX = s; scaleY = s }
}

@Composable
private fun Bone(modifier: Modifier) {
    val alpha by rememberInfiniteTransition(label = "shimmer").animateFloat(
        0.06f, 0.16f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)))
}

// هيكل الرئيسية: بنر ثم أقسام ثم كروت منتجات
@Composable
fun SkeletonHome() = Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Bone(Modifier.fillMaxWidth().aspectRatio(2.33f))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(4) { Bone(Modifier.weight(1f).height(72.dp)) } }
    repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { Bone(Modifier.weight(1f).height(190.dp)) } } }
}

@Composable
fun SkeletonList() = Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    repeat(4) { Bone(Modifier.fillMaxWidth().height(96.dp)) }
}
