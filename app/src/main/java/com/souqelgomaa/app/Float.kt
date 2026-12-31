package com.souqelgomaa.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// صفحة صغيرة في نص الشاشة فوق الصفحة، بخط أصغر شوية
@Composable
fun FloatPage(close: () -> Unit, content: @Composable ColumnScope.(maxHeight: androidx.compose.ui.unit.Dp) -> Unit) {
    val max = (LocalConfiguration.current.screenHeightDp * 0.93f).dp
    val d = LocalDensity.current
    DisposableEffect(Unit) { FlyHeart.windows++; onDispose { FlyHeart.windows-- } }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalDensity provides Density(d.density * 0.93f, d.fontScale * 1.08f)) {
            val level = FlyHeart.windows
            FlyingHeart(level)
            Surface(Modifier.trackTap().fillMaxWidth(0.97f).heightIn(max = max).imePadding(), shape = RoundedCornerShape(22.dp), shadowElevation = 8.dp) {
                Column { content(max) }
            }
        }
    }
}
