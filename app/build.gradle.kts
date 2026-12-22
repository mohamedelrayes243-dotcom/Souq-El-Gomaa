plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.souqelgomaa.app"
    compileSdk = 35
    defaultConfig { applicationId = "com.souqelgomaa.app"; minSdk = 24; targetSdk = 35; versionCode = 1; versionName = "1.0" }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("io.coil-kt:coil-compose:2.7.0")
}

// ينسخ الصور والفيديو والأيقونة من أي مكان في المستودع
val media = layout.buildDirectory.dir("media").get().asFile
val photos = setOf("prod", "prod2", "prod3", "prod4", "meet1", "meet2", "meet3", "meet4")
rootDir.walk().onEnter { it.name != "build" && !it.name.startsWith(".") }.filter { it.isFile }.forEach {
    val name = it.nameWithoutExtension.lowercase()
    val ext = it.extension.lowercase()
    val image = ext in setOf("png", "jpg", "jpeg", "webp")
    if (image && name in photos) it.copyTo(File(media, "assets/$name"), true)
    if (image && name == "nitro") it.copyTo(File(media, "res/drawable/nitro.$ext"), true)
    if (name == "start" && ext in setOf("mp4", "webm", "3gp")) it.copyTo(File(media, "res/raw/start.$ext"), true)
}
android {
    sourceSets.getByName("main") { res.srcDir(File(media, "res")); assets.srcDir(File(media, "assets")) }
    signingConfigs.getByName("debug") { storeFile = rootProject.file("debug.keystore") }
}
dependencies { implementation("com.google.android.gms:play-services-auth:21.3.0") }

