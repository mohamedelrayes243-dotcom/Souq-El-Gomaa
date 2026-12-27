package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Favorites(open: (String) -> Unit, browse: () -> Unit) {
    val list = Store.products.filter { it.id in Store.favs }
    if (list.isNotEmpty()) ProductList(list, open)
    else Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(120.dp).clip(CircleShape).background(Color(0xFFFFE3E3)), Alignment.Center) {
            Icon(Icons.Filled.FavoriteBorder, null, Modifier.size(56.dp), tint = Color(0xFFE5484D))
        }
        Text("المفضلة فارغة حالياً", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("احفظ منتجاتك المفضلة للوصول إليها بسرعة في أي وقت.", color = Color.Gray, textAlign = TextAlign.Center)
        Button(browse, shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.White)) { Text("🧭 تصفح المنتجات") }
    }
}

// رابط تغيير كلمة المرور بيوصل على الإيميل
@Composable
fun ResetPassword(start: String, close: () -> Unit) {
    val c = LocalContext.current
    var mail by remember { mutableStateOf(start) }
    var sent by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text("نسيت كلمة المرور") },
        text = {
            if (sent) Text("لو $mail مسجل عندنا هيوصلك رابط (مش كود) خلال دقايق. افتحه واكتب كلمة المرور الجديدة. بص كمان في Spam.")
            else Column { Field(mail, "البريد الإلكتروني") { mail = it }; Text("لو حسابك برقم موبايل بس، كلم المدير.", fontSize = 12.sp) }
        },
        confirmButton = {
            TextButton({
                if (sent) close()
                else if ("@" !in mail) c.toast("اكتب البريد الإلكتروني")
                else auth.also { it.setLanguageCode("ar") }.sendPasswordResetEmail(mail.trim()).addOnSuccessListener {
                    sent = true
                    ring(c, "reset_${System.currentTimeMillis()}", "🔑 تغيير كلمة المرور", "افتح الإيميل (وشوف Spam) واضغط على الرابط")
                }
                    .addOnFailureListener { c.toast("تعذر الإرسال: ${it.message}") }
            }) { Text(if (sent) "تمام" else "إرسال") }
        },
        dismissButton = { TextButton(close) { Text("إلغاء") } })
}