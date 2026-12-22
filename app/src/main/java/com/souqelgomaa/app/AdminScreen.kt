package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AdminGreen = Color(0xFF006B4F)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    onBack: () -> Unit,
    onOpenManager: (String) -> Unit = {}
) {
    var selected by remember { mutableStateOf("الرئيسية") }

    val sections = listOf(
        Triple("المنتجات", "إضافة وتعديل ومراجعة المنتجات", Icons.Default.List),
        Triple("الأقسام", "تنظيم أقسام المتجر", Icons.Default.Home),
        Triple("الطلبات", "متابعة الطلبات وحالاتها", Icons.Default.ShoppingCart),
        Triple("التجار", "إدارة حسابات التجار", Icons.Default.Storefront),
        Triple("العملاء", "متابعة حسابات العملاء", Icons.Default.Person),
        Triple("العروض والكوبونات", "إدارة الخصومات والعروض", Icons.Default.Star),
        Triple("الإشعارات", "إرسال ومتابعة الإشعارات", Icons.Default.Notifications),
        Triple("الرسائل والدعم", "خدمة العملاء والرسائل", Icons.Default.Email),
        Triple("إعدادات المتجر", "إعدادات وتشغيل المتجر", Icons.Default.Settings)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("إدارة سوق الجمعة", fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AdminGreen,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFFF4F7F5))
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AdminGreen),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        "مرحباً بك في لوحة الإدارة 👋",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Souq El Gomaa",
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text("لوحة التحكم", fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard("المنتجات", Store.products.size.toString(), Modifier.weight(1f))
                StatCard("الأقسام", Store.categories.size.toString(), Modifier.weight(1f))
            }

            Spacer(Modifier.height(10.dp))

            StatCard(
                "عناصر السلة الحالية",
                Store.cart.values.sum().toString(),
                Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(22.dp))

            Text("إدارة المتجر", fontSize = 19.sp, fontWeight = FontWeight.Bold)

            Spacer(Modifier.height(10.dp))

            sections.forEach { section ->
                AdminMenuItem(
                    title = section.first,
                    subtitle = section.second,
                    icon = section.third,
                    selected = selected == section.first,
                    onClick = {
                        selected = section.first
                        onOpenManager(section.first)
                    }
                )
            }

            Spacer(Modifier.height(18.dp))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFFF3D8)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    "تنبيه أمني: يجب ربط صلاحيات المدير والتاجر بقواعد Firebase والتحقق من هوية المستخدم قبل السماح بتعديل البيانات.",
                    modifier = Modifier.padding(14.dp),
                    color = Color(0xFF765000),
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Color.Gray, fontSize = 13.sp)
            Text(
                value,
                color = AdminGreen,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AdminMenuItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Color(0xFFE2F2EB) else Color.White
        )
    ) {
        Row(
            Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = AdminGreen,
                modifier = Modifier.size(28.dp)
            )

            Spacer(Modifier.width(13.dp))

            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color.Gray, fontSize = 12.sp)
            }

            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = Color.Gray
            )
        }
    }
}