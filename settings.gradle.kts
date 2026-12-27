pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "ZadAlMuslim"
// بناء iOS على خادم macOS لا يحتاج تطبيق أندرويد (IOS_ONLY=1)
if (System.getenv("IOS_ONLY") == null) include(":app")
include(":shared")
include(":ui")
include(":iosui")
