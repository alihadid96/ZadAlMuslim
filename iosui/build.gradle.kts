// واجهة iOS (Compose Multiplatform). وحدة خاصة بـ iOS فلا تمس مكتبات واجهة أندرويد.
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
            implementation(project(":shared"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.components.resources)
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "com.zad.muslim.ios.res"
    generateResClass = always
}
