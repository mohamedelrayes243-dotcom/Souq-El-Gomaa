
package com.souqelgomaa.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
    val isAdmin = Session.role == "admin"

    val options = if (isAdmin) {
        listOf(
            "لوحة الإدارة",
            "إدارة المنتجات",
            "إدارة الأقسام",
            "الطلبات",
            "التجار",
            "العملاء",
            "العروض والكوبونات",
            "إعدادات المتجر"
        )
    } else {
        listOf(
            "لوحة التاجر",
            "منتجاتي",
            "طلباتي",
            "إحصائيات المبيعات"
        )
    }

    Scaffold(
        containerColor = Color(0xFFF4F7F5),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isAdmin) "إدارة سوق الجمعة" else "لوحة التاجر",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF006B4F)
                    ),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "مرحباً بك 👋",
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Souq El Gomaa",
                            color = Color.White
                        )
                    }
                }
            }

            items(options.size) { index ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            // سيتم ربط كل قسم بوظيفته في المرحلة التالية
                        },
                    shape = RoundedCornerShape(15.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            tint = Color(0xFF006B4F)
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            options[index],
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = null,
                            tint = Color.Gray
                        )
                    }
                }
            }

            item {
                if (isAdmin) {
                    Text(
                        "صلاحيات الإدارة يجب تأمينها من خلال Firebase Rules.",
                        color = Color(0xFF8A6500),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
