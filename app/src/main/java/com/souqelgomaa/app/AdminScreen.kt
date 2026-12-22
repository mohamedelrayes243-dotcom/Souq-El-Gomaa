
package com.souqelgomaa.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
    onOpenManager: (String) -> Unit = {}
) {
    val role = Session.role.lowercase()
    val isAdmin = role == "admin"
    val isMerchant = role == "merchant"

    var selected by remember { mutableStateOf("الرئيسية") }

    val adminSections = listOf(
        Triple("المنتجات", "إضافة وتعديل ومراجعة المنتجات", Icons.Default.Inventory),
        Triple("الأقسام", "إدارة أقسام المتجر", Icons.Default.Category),
        Triple("الطلبات", "متابعة جميع طلبات المتجر", Icons.Default.ShoppingBag),
        Triple("التجار", "إدارة حسابات التجار", Icons.Default.Store),
        Triple("العملاء", "متابعة حسابات العملاء", Icons.Default.People),
        Triple("العروض والكوبونات", "إدارة الخصومات والعروض", Icons.Default.LocalOffer),
        Triple("الإشعارات", "إرسال الإشعارات", Icons.Default.Notifications),
        Triple("الرسائل والدعم", "خدمة العملاء والرسائل", Icons.Default.SupportAgent),
        Triple("إعدادات المتجر", "إعدادات وتشغيل المتجر", Icons.Default.Settings)
    )

    val merchantSections = listOf(
        Triple("منتجاتي", "إضافة وتعديل منتجات متجرك", Icons.Default.Inventory),
        Triple("طلبات متجري", "متابعة طلبات العملاء", Icons.Default.ShoppingBag),
        Triple("إشعاراتي", "إشعارات وطلبات متجرك", Icons.Default.Notifications),
        Triple("رسائل العملاء", "التواصل مع العملاء", Icons.Default.Message),
        Triple("بيانات المتجر", "عرض بيانات متجرك", Icons.Default.Store)
    )

    val sections = when {
        isAdmin -> adminSections
        isMerchant -> merchantSections
        else -> emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isAdmin) "إدارة المتجر"
                        else "لوحة التاجر",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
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

        if (!isAdmin && !isMerchant) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF4F7F5))
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = AdminGreen,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        "ليس لديك صلاحية الدخول",
                        fontWeight = FontWeight.Bold
                    )
                    Text("هذه الصفحة مخصصة للمدير والتاجر فقط.")
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AdminGreen
                        )
                    ) {
                        Text("رجوع")
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF4F7F5))
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = AdminGreen
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (isAdmin)
                                "مرحباً بك في لوحة المدير 👋"
                            else
                                "مرحباً بك في لوحة التاجر 👋",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Souq El Gomaa",
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Text(
                            if (isAdmin) "صلاحية مدير المتجر"
                            else "صلاحية إدارة متجرك",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    if (isAdmin) "لوحة تحكم المدير"
                    else "إدارة متجري",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(12.dp))

                if (isAdmin) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            "المنتجات",
                            Store.products.size.toString(),
                            Modifier.weight(1f)
                        )
                        StatCard(
                            "الأقسام",
                            Store.categories.size.toString(),
                            Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    StatCard(
                        "عناصر السلة الحالية",
                        Store.cart.values.sum().toString(),
                        Modifier.fillMaxWidth()
                    )
                } else {
                    StatCard(
                        "منتجات المتجر المحملة",
                        Store.products.size.toString(),
                        Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    "الخدمات والإدارة",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )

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
                        "تنبيه: إظهار الأقسام حسب الدور داخل الواجهة لا يغني عن حماية البيانات بصلاحيات Firebase وقواعد Firestore.",
                        modifier = Modifier.padding(14.dp),
                        color = Color(0xFF765000),
                        fontSize = 13.sp
                    )
                }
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
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            containerColor = if (selected)
                Color(0xFFE2F2EB)
            else
                Color.White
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
                Text(
                    subtitle,
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }

            Icon(
                Icons.Default.ChevronLeft,
                contentDescription = null,
                tint = Color.Gray
            )
        }
    }
}
