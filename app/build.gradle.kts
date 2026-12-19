plugins {
    id("com.android.application")
}

android {
    namespace = "dev.plasmadeck"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.plasmadeck"
        minSdk = 29
        targetSdk = 28
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = 10 + run
        versionName = "0.3.$run"

        buildConfigField("String", "ROOTFS_URL", "\"${System.getenv("ROOTFS_URL") ?: ""}\"")
        buildConfigField("String", "ROOTFS_SHA256", "\"${System.getenv("ROOTFS_SHA256") ?: ""}\"")
    }

    val keystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    if (keystorePath != null && file(keystorePath).exists()) {
        signingConfigs.getByName("debug") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "plasmadeck"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":lorie"))
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}
