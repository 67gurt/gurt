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
        versionCode = 1
        versionName = "0.2"

        buildConfigField(
            "String", "ROOTFS_URL",
            "\"https://github.com/termux/proot-distro/releases/download/v4.30.1/debian-trixie-aarch64-pd-v4.30.1.tar.xz\""
        )
        buildConfigField("String", "ROOTFS_SHA256", "\"\"")
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":lorie"))
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
}
