plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

extra["foonixCompileSdk"] = libs.versions.compileSdk.get().toInt()
extra["foonixMinSdk"] = libs.versions.minSdk.get().toInt()
extra["foonixTargetSdk"] = libs.versions.targetSdk.get().toInt()
extra["foonixNdkVersion"] = libs.versions.ndkVersion.get()
extra["foonixCmakeVersion"] = libs.versions.cmakeVersion.get()
extra["foonixAbis"] = listOf("arm64-v8a", "x86_64")
