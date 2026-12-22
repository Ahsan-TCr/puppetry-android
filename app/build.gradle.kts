import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val appVersionCode = providers.environmentVariable("APP_VERSION_CODE")
    .orNull
    ?.toIntOrNull()
    ?: versionProps.getProperty("VERSION_CODE")?.toIntOrNull()
    ?: 1

val appVersionName = providers.environmentVariable("APP_VERSION_NAME")
    .orNull
    ?.takeIf { it.isNotBlank() }
    ?: versionProps.getProperty("VERSION_NAME")
        ?.trim()
        ?.takeIf { it.isNotBlank() && !it.contains("{{") && !it.contains("}}") }
    ?: "1.0.0"

val githubRepoSlug = providers.environmentVariable("GITHUB_REPOSITORY")
    .orNull
    ?: ""

val envKeystorePath = providers.environmentVariable("KEYSTORE_PATH").orNull
val envStorePassword = providers.environmentVariable("STORE_PASSWORD").orNull
val envKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull
val envKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull

val releaseKeystoreFile = envKeystorePath
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.exists() }

val hasReleaseSigning = releaseKeystoreFile != null &&
    !envStorePassword.isNullOrBlank() &&
    !envKeyAlias.isNullOrBlank() &&
    !envKeyPassword.isNullOrBlank()

android {
    namespace = "{{PACKAGE_NAME}}"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "{{PACKAGE_NAME}}"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "GITHUB_REPO", "\"$githubRepoSlug\"")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = releaseKeystoreFile
                storePassword = envStorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    debugImplementation(libs.androidx.ui.tooling)
}
