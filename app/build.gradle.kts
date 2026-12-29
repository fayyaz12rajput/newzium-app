plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "com.newzium.app"; compileSdk = 36
    defaultConfig { applicationId = "com.newzium.app"; minSdk = 24; targetSdk = 36; versionCode = 1; versionName = "1.0" }
    signingConfigs { create("release") {
        storeFile = file("../signing/newzium-release.keystore")
        storePassword = System.getenv("NEWZIUM_STORE_PASSWORD") ?: project.findProperty("NEWZIUM_STORE_PASSWORD") as? String ?: ""
        keyAlias = "newzium"
        keyPassword = System.getenv("NEWZIUM_KEY_PASSWORD") ?: project.findProperty("NEWZIUM_KEY_PASSWORD") as? String ?: ""
    } }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.09.00"); implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui"); implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3:1.3.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
}
