
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AdminGreen = Color(0xFF006B4F)

@Composable
fun AdminScreen(
    onBack: () -> Unit,
    onOpenManager: (String) -> Unit
) {
    val items = listOf(
        Triple("📦", "المنتجات", "products"),
        Triple("🗂️", "الأقسام", "categories"),
        Triple("🛒", "الطلبات", "orders"),
        Triple("👥", "العملاء", "customers"),
        Triple("🏪", "المتاجر", "stores"),
        Triple("🏷️", "العروض والكوبونات", "offers"),
        Triple("💬", "الدعم الفني", "support"),
        Triple("⚙️", "الإعدادات", "settings")
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("لوحة تحكم الإدارة") },
                navigationIcon = {
                    Text(
                        "←",
                        modifier = Modifier
                            .clickable { onBack() }
                            .padding(horizontal = 16.dp),
                        fontSize = 26.sp,
                        color = AdminGreen
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F7F6))
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = AdminGreen
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "مرحباً بك في الإدارة",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "إدارة متجر سوق الجمعة",
                            color = Color.White
                        )
                    }
                }
            }

            item {
                Text(
                    "ملخص المتجر",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminStat("المنتجات", Store.products.size.toString(), Modifier.weight(1f))
                    AdminStat("الأقسام", Store.categories.size.toString(), Modifier.weight(1f))
                    AdminStat("السلة", Store.cart.size.toString(), Modifier.weight(1f))
                }
            }

            item {
                Text(
                    "إدارة المتجر",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            items(items.size) { index ->
                val item = items[index]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenManager(item.third) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    ),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.first, fontSize = 25.sp)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            item.second,
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text("‹", fontSize = 28.sp, color = AdminGreen)
                    }
                }
            }

            item {
                Text(
                    "🔐 احرص على حماية حساب الإدارة وعدم مشاركة بيانات الدخول.",
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun AdminStat(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                color = AdminGreen,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(title, fontSize = 12.sp, color = Color.Gray)
        }
    }
}
