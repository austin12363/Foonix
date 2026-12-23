plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

val prebuiltAvcodecArm64 = rootProject.file("native/third_party/prebuilt/arm64-v8a/lib/libavcodec.a")
val enableNativeBuild = (findProperty("foonixEnableNative")?.toString()?.toBoolean() == true) ||
    prebuiltAvcodecArm64.exists()

android {
    namespace = "org.foonix.core.engine"
    compileSdk = rootProject.extra["foonixCompileSdk"] as Int
    ndkVersion = rootProject.extra["foonixNdkVersion"] as String

    defaultConfig {
        minSdk = rootProject.extra["foonixMinSdk"] as Int

        if (enableNativeBuild) {
            ndk {
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
            externalNativeBuild {
                cmake {
                    cppFlags += listOf("-std=c++20", "-O2", "-frtti", "-fexceptions")
                    arguments += listOf("-DANDROID_STL=c++_shared")
                }
            }
        }
    }

    if (enableNativeBuild) {
        externalNativeBuild {
            cmake {
                path = file("../../native/engine/CMakeLists.txt")
                version = libs.versions.cmakeVersion.get()
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:scripting"))
    implementation(project(":core:database"))
    implementation(project(":core:storage"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
