import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// المنطق وقواعد البيانات المشتركة بين أندرويد و iOS (بلا واجهات)
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            // التاريخ والوقت على النظامين (على أندرويد فوق java.time نفسها)
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.6.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        iosMain.dependencies {
            // SQLite لنظام iOS؛ أندرويد يبقى على SQLiteDatabase نفسه
            implementation("androidx.sqlite:sqlite-bundled:2.5.0")
        }
    }
}

android {
    namespace = "com.zad.muslim.shared"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
