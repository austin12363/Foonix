plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.foonix.player"
    compileSdk = rootProject.extra["foonixCompileSdk"] as Int

    defaultConfig {
        applicationId = "org.foonix.player"
        minSdk = rootProject.extra["foonixMinSdk"] as Int
        targetSdk = rootProject.extra["foonixTargetSdk"] as Int
        versionCode = libs.versions.versionCode.get().toInt()
        versionName = libs.versions.versionName.get()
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
}
