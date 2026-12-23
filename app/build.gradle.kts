import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val releaseKeystorePath = System.getenv("FOONIX_KEYSTORE_PATH").orEmpty()
val releaseKeystorePassword = System.getenv("FOONIX_KEYSTORE_PASSWORD").orEmpty()
val releaseKeyAlias = System.getenv("FOONIX_KEY_ALIAS").orEmpty()
val releaseKeyPassword = System.getenv("FOONIX_KEY_PASSWORD").orEmpty()
val hasReleaseSigning = releaseKeystorePath.isNotBlank() &&
    File(releaseKeystorePath).exists() &&
    releaseKeystorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

android {
    namespace = "org.foonix.player"
    compileSdk = 35
    ndkVersion = rootProject.extra["foonixNdkVersion"] as String

    defaultConfig {
        applicationId = "org.foonix.player"
        minSdk = 26
        targetSdk = 35
        versionCode = 160200
        versionName = "0.16.2"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/INDEX.LIST",
            )
        }
    }

    lint {
        // Upstream Fooyin .ts locale catalogs are partially translated; Qt plural forms
        // map imperfectly to Android CLDR quantity rules.
        disable += setOf("MissingTranslation", "MissingQuantity", "ImpliedQuantity")
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:scripting"))
    implementation(project(":core:database"))
    implementation(project(":core:storage"))
    implementation(project(":core:engine"))
    implementation(project(":core:plugins"))

    implementation(project(":feature:layout"))
    implementation(project(":feature:library"))
    implementation(project(":feature:playlist"))
    implementation(project(":feature:player"))
    implementation(project(":feature:visualiser"))
    implementation(project(":feature:converter"))
    implementation(project(":feature:tools"))
    implementation(project(":feature:settings"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.documentfile)

    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.session)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
}
