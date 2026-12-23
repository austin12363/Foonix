plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.foonix.core.plugins"
    compileSdk = rootProject.extra["foonixCompileSdk"] as Int

    defaultConfig {
        minSdk = rootProject.extra["foonixMinSdk"] as Int
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:database"))
}
