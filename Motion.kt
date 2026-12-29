package com.souqelgomaa.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// أزرار بنفس أسماء Material وفيها اهتزاز، فكل الشاشات (ومنها الإدارة) بتستخدمها تلقائياً
@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape, colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(), border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) = androidx.compose.material3.Button({ Haptic.tap(); onClick() }, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    content: @Composable RowScope.() -> Unit
) = androidx.compose.material3.OutlinedButton({ Haptic.tap(); onClick() }, modifier, enabled, shape, colors, content = content)

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape, colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit
) = androidx.compose.material3.TextButton({ Haptic.tap(); onClick() }, modifier, enabled, shape, colors, contentPadding = contentPadding, content = content)

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    androidx.compose.material3.IconButton({ Haptic.tap(); onClick() }, modifier, enabled, content = content)

// صورة بهيكل تحميل لحد ما توصل
@Composable
fun AsyncImage(model: Any?, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    var loading by remember(model) { mutableStateOf(true) }
    var bone = modifier
    if (loading) {
        val a by rememberInfiniteTransition(label = "img").animateFloat(0.06f, 0.16f,
            infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
        bone = modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = a))
    }
    coil.compose.AsyncImage(model, contentDescription, bone, contentScale = contentScale,
        onSuccess = { loading = false }, onError = { loading = false })
}

// نطة لما العدد يتغير (إضافة للسلة أو المفضلة)
fun Modifier.countBounce(count: Int, selected: Boolean): Modifier = composed {
    val s = remember { Animatable(1f) }
    LaunchedEffect(count, selected) { s.snapTo(if (count > 0 || selected) 1.35f else 1f); s.animateTo(1f, spring(0.4f, Spring.StiffnessMediumLow)) }
    graphicsLayer { scaleX = s.value; scaleY = s.value }
}

// فلتر أو اختيار قسم في نافذة سفلية
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetPicker(title: String, options: List<String>, selected: String, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }, Modifier.padding(horizontal = 12.dp)) { Text("$title: ${selected.ifEmpty { "الكل" }} ▾") }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(title, Modifier.padding(horizontal = 20.dp), fontSize = 20.sp)
            (listOf("") + options).forEach { o ->
                ListItem(headlineContent = { Text(o.ifEmpty { "الكل" }) },
                    trailingContent = { RadioButton(selected == o, null) },
                    modifier = Modifier.clickable { Haptic.tap(); pick(o); open = false })
            }
        }
    }
}