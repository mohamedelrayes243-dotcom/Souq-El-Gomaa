
package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Landing(onStart: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3F7F5)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Surface(
                modifier = Modifier.size(110.dp),
                shape = RoundedCornerShape(30.dp),
                color = Color(0xFF006B4F)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(58.dp)
                    )
                }
            }

            Text(
                "🐎 سوق الجمعة",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF006B4F)
            )

            Text(
                "كل احتياجاتك في مكان واحد",
                fontSize = 17.sp,
                color = Color.DarkGray
            )

            Text(
                "تسوق بسهولة، اكتشف المنتجات والعروض، وتابع طلباتك من تطبيق واحد.",
                fontSize = 14.sp,
                color = Color.Gray
            )

            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF006B4F)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("ابدأ التسوق", fontSize = 17.sp)
            }
        }
    }
}
