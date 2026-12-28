import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// الشاشات المشتركة (Compose Multiplatform): يستخدمها تطبيق أندرويد ونسخة iOS معاً.
// ما يخص كل نظام (الخطوط من موارد أندرويد، صورة المشاركة، الاهتزاز…) في androidMain و iosMain.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(compose.runtime)
            api(compose.foundation)
            api(compose.ui)
            api(compose.material3)
            api("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            api("org.jetbrains.androidx.navigation:navigation-compose:2.9.0-beta03")
            implementation("org.jetbrains.androidx.savedstate:savedstate:1.3.1")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
        }
        androidMain.dependencies {
            implementation("androidx.core:core-ktx:1.13.1")
            implementation("androidx.activity:activity-compose:1.9.2")
        }
    }
}

android {
    namespace = "com.zad.muslim.uikit"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
