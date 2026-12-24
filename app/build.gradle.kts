plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.clefplay.player"
    compileSdk = 34
    defaultConfig { applicationId = "com.clefplay.music"; minSdk = 24; targetSdk = 34; versionCode = 1; versionName = "2.0" }
    // Put key.jks in the project root to sign with your own key; otherwise the debug key is used.
    val ownKey = rootProject.file("key.jks")
    signingConfigs {
        if (ownKey.exists()) create("own") {
            storeFile = ownKey
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName(if (ownKey.exists()) "own" else "debug") }
    }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }
    compileOptions { isCoreLibraryDesugaringEnabled = true; sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.2")
    implementation(project(":core"))
    implementation("dev.chrisbanes.haze:haze:1.1.1")
}
