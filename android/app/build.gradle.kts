import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localFile = rootProject.file("local.properties")
val localProps = Properties()
if (localFile.exists()) localFile.inputStream().use { localProps.load(it) }

android {
    namespace = "co.edu.uniminuto.reporte"
    compileSdk = 34

    defaultConfig {
        applicationId = "co.edu.uniminuto.reporte"
        minSdk = 26   // java.time (fechas) requiere Android 8.0+
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        // URL del servicio en Cloud Run y llave de API: se leen de android/local.properties
        // (archivo que NO se sube a git). Ver README, sección "Configurar la app".
        buildConfigField("String", "API_URL", "\"${localProps.getProperty("API_URL") ?: "https://TU-SERVICIO.run.app"}\"")
        buildConfigField("String", "API_KEY", "\"${localProps.getProperty("API_KEY") ?: "CAMBIAR-POR-TU-LLAVE"}\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
