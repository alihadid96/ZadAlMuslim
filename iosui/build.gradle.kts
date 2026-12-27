// نقطة دخول iOS: تجمع الشاشات المشتركة (:ui) في إطار ManhalKit الذي يستخدمه تطبيق Xcode.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ManhalKit"
            isStatic = true
        }
    }

    sourceSets {
        iosMain.dependencies {
            implementation(project(":ui"))
            implementation("androidx.sqlite:sqlite-bundled:2.5.0")
        }
    }
}
