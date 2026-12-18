plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.plasmadeck"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.plasmadeck"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += "arm64-v8a" }

        buildConfigField(
            "String", "ROOTFS_URL",
            "\"https://github.com/termux/proot-distro/releases/download/v4.30.1/debian-trixie-aarch64-pd-v4.30.1.tar.xz\""
        )
        buildConfigField("String", "ROOTFS_SHA256", "\"\"")
    }

    buildFeatures { buildConfig = true }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}
