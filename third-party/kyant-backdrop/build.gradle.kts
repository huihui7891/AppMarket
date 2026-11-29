import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// AppMarket Android-only integration of Kyant0/AndroidLiquidGlass 2.0.0.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    compilerOptions.freeCompilerArgs.add("-Xcontext-parameters")
    android {
        namespace = "com.kyant.backdrop"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }
    sourceSets {
        commonMain.dependencies {
            implementation("androidx.compose.foundation:foundation:1.11.2")
            api("androidx.compose.ui:ui:1.11.2")
            implementation("io.github.kyant0:shapes:1.2.0")
            implementation("org.jetbrains:annotations:26.1.0")
        }
    }
}