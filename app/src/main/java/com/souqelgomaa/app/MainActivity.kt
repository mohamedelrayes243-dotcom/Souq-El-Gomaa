
@Composable
fun App() {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"

    val tabs = listOf(
        Triple("home", "الرئيسية", "🏠"),
        Triple("cats", "الأقسام", "🗂️"),
        Triple("favs", "المفضلة", "♡"),
        Triple("cart", "السلة", "🛒"),
        Triple("me", "حسابي", "👤")
    )

    val c = LocalContext.current
    var adminSection by remember { mutableStateOf<String?>(null) }

    fun go(r: String) {
        nav.navigate(r) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        topBar = {
            if (route != "admin") {
                Header(
                    back = if (tabs.none { it.first == route }) {
                        { nav.popBackStack(); Unit }
                    } else null,
                    go = { r ->
                        if (r == "admin") {
                            nav.navigate("admin") {
                                launchSingleTop = true
                            }
                        } else if (tabs.any { it.first == r }) {
                            go(r)
                        } else {
                            nav.navigate(r)
                        }
                    },
                    home = route == "home"
                )
            }
        },
        bottomBar = {
            if (tabs.any { it.first == route }) {
                NavigationBar {
                    tabs.forEach { (r, label, icon) ->
                        val count = when (r) {
                            "cart" -> Store.cart.size
                            "favs" -> Store.favs.size
                            else -> 0
                        }

                        NavigationBarItem(
                            selected = route == r,
                            onClick = { go(r) },
                            label = { Text(label) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (count > 0) Badge { Text("$count") }
                                    }
                                ) {
                                    Text(icon, fontSize = 22.sp)
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { pad ->

        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(pad)
        ) {

            val open = { id: String ->
                nav.navigate("product/$id")
            }

            composable("home") {
                Home(open)
            }

            composable("cats") {
                LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Big("🛍️ كل المنتجات") {
                            nav.navigate("all")
                        }
                    }

                    items(Store.categories) { category ->
                        Card(
                            Modifier.padding(6.dp).clickable {
                                nav.navigate("cat/${category.id}")
                            }
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    category.icon.ifEmpty { "🛍️" },
                                    style = MaterialTheme.typography.displaySmall
                                )
                                Text(category.name)
                            }
                        }
                    }
                }
            }

            composable("cat/{id}") { entry ->
                val id = entry.arguments?.getString("id")
                val ids = Store.categories
                    .filter { it.parent == id }
                    .map { it.id } + id

                Grid(
                    Store.products.filter { it.category in ids },
                    open
                )
            }

            composable("all") {
                Grid(Store.products, open)
            }

            composable("food") {
                val roots = Store.categories
                    .filter { "مأكولات" in it.name || "مطاعم" in it.name }
                    .map { it.id }

                val ids = roots + Store.categories
                    .filter { it.parent in roots }
                    .map { it.id }

                Grid(
                    Store.products.filter { it.category in ids },
                    open
                )
            }

            composable("notifications") {
                Inbox("notifications")
            }

            composable("messages") {
                Inbox("messages")
            }

            composable("favs") {
                Grid(
                    Store.products.filter { it.id in Store.favs },
                    open
                )
            }

            composable("product/{id}") { entry ->
                Store.products.find {
                    it.id == entry.arguments?.getString("id")
                }?.let {
                    Details(it)
                }
            }

            composable("cart") {
                Cart {
                    nav.navigate(
                        if (auth.currentUser == null) "me"
                        else "checkout"
                    )
                }
            }

            composable("me") {
                Account({ go("home") }) {
                    nav.navigate("orders")
                }
            }

            composable("checkout") {
                Checkout { go("home") }
            }

            composable("orders") {
                Orders()
            }

            // لوحة إدارة المتجر داخل التطبيق
            composable("admin") {
                AdminScreen(
                    onBack = {
                        nav.popBackStack()
                    },
                    onOpenManager = { section ->
                        adminSection = section
                    }
                )
            }
        }

        // نافذة الأقسام الإدارية
        adminSection?.let { section ->
            AlertDialog(
                onDismissRequest = {
                    adminSection = null
                },
                title = {
                    Text(section)
                },
                text = {
                    Text(
                        "تم فتح قسم $section في لوحة الإدارة. " +
                        "وظائف إدارة البيانات والعمليات سيتم ربطها في الخطوة التالية."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            adminSection = null
                        }
                    ) {
                        Text("حسنًا")
                    }
                }
            )
        }
    }
}
