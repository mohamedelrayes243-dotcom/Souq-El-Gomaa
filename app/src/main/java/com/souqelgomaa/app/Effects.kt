package com.souqelgomaa.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

// أصوات قصيرة متولدة في الكود (من غير ملفات)، وبتسكت لو الموبايل صامت
object Sound {
    private val cache = mutableMapOf<Int, AudioTrack>()
    fun play(freq: Int) {
        val c = Haptic.view?.context ?: return
        if (!Config.shows("sound")) return
        if ((c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            val track = cache.getOrPut(freq) {
                val rate = 22050
                val data = ShortArray(rate * 7 / 100) { n ->
                    val fade = 1.0 - n / (rate * 0.07)
                    (kotlin.math.sin(2 * Math.PI * freq * n / rate) * fade * fade * 7000).toInt().toShort()
                }
                AudioTrack(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build(),
                    AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    data.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE).also { it.write(data, 0, data.size) }
            }
            track.stop(); track.reloadStaticData(); track.play()
        }
    }
}

// القلب الطاير: من مكان اللمسة لحد أيقونة المفضلة (إحداثيات الشاشة)
object FlyHeart {
    var tap = Offset.Zero
    var target = Offset.Zero
    var cartTarget = Offset.Zero
    var toCart by mutableStateOf(false)
    var from by mutableStateOf(Offset.Zero)
    var shot by mutableStateOf(0)
    var windows by mutableStateOf(0) // أعلى نافذة هي اللي بترسم القلب
    fun launch(cart: Boolean = false) { toCart = cart; from = tap; shot++ }
}

fun Modifier.trackTap(): Modifier = composed {
    val view = LocalView.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInWindow() }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val screen = IntArray(2).also { view.getLocationOnScreen(it) }
            FlyHeart.tap = origin + down.position + Offset(screen[0].toFloat(), screen[1].toFloat())
        }
    }
}

@Composable
fun FlyingHeart(level: Int) {
    val shot = FlyHeart.shot
    val start = remember { shot }
    val t = remember { Animatable(1f) }
    LaunchedEffect(shot) {
        if (shot != start) { t.snapTo(0f); t.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    }
    if (level != FlyHeart.windows || t.value >= 1f) return
    val view = LocalView.current
    val size = with(LocalDensity.current) { 64.dp.roundToPx() }
    val p = t.value
    val a = FlyHeart.from
    val b = if (FlyHeart.toCart) FlyHeart.cartTarget else FlyHeart.target
    // مسار منحني لفوق
    val mid = Offset((a.x + b.x) / 2, minOf(a.y, b.y) - size * 3)
    val q = 1 - p
    val at = a * (q * q) + mid * (2 * q * p) + b * (p * p)
    Popup(object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
            val screen = IntArray(2).also { view.rootView.getLocationOnScreen(it) }
            return IntOffset((at.x - screen[0] - size / 2).toInt(), (at.y - screen[1] - size / 2).toInt())
        }
    }, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        Icon(if (FlyHeart.toCart) Icons.Filled.ShoppingCart else Icons.Filled.Favorite, null, Modifier.graphicsLayer {
            val s = if (p < 0.25f) 0.6f + p * 4 else 1.6f - (p - 0.25f) * 1.4f
            scaleX = s; scaleY = s; rotationZ = 18f * kotlin.math.sin(p * 9f)
        }.size(36.dp), tint = if (FlyHeart.toCart) Green else Color(0xFFE53935))
    }
}
