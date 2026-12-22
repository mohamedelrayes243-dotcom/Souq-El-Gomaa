
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Work() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("خدمات سوق الجمعة") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F7F6))
                .padding(padding)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🛠️", fontSize = 55.sp)
            Spacer(Modifier.height(12.dp))

            Text(
                "خدمات سوق الجمعة",
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF006B4F)
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "كل ما تحتاجه لإدارة ومتابعة خدمات المتجر.",
                color = Color.Gray
            )

            Spacer(Modifier.height(24.dp))

            WorkCard("📦", "متابعة الطلبات", "تابع حالة طلباتك ومشترياتك.")
            WorkCard("🚚", "الشحن والتوصيل", "خدمات توصيل الطلبات.")
            WorkCard("💬", "خدمة العملاء", "تواصل مع فريق الدعم.")
        }
    }
}

@Composable
private fun WorkCard(
    icon: String,
    title: String,
    description: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(description, color = Color.Gray, fontSize = 13.sp)
            }
        }
    }
}
