package com.zad.muslim.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.zad.muslim.data.AndroidPacks
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.Prefs
import com.zad.muslim.data.Repo
import com.zad.muslim.data.UserDb
import com.zad.muslim.ui.screens.*
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    @Volatile private var ready = false
    private var pendingOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !ready }
        thread { runCatching { ContentDb.get(applicationContext) }; ready = true }
        enableEdgeToEdge()
        AndroidHooks.install(applicationContext)
        pendingOpen = intent?.getStringExtra("open")
        val prefs = Prefs(this)
        val state = AppState(prefs)
        // شاشة البداية المتحركة عند الفتح العادي فقط (لا تؤخر الفتح من إشعار أو بعد تدوير الشاشة)
        val showIntro = savedInstanceState == null && pendingOpen == null
        setContent {
            ZadAppContent(
                state = state,
                repo = remember { Repo(applicationContext) },
                user = remember { UserDb.get(applicationContext) },
                packs = remember { AndroidPacks(applicationContext) },
                open = pendingOpen,
                consumed = { pendingOpen = null },
                showIntro = showIntro,
                platformRoutes = { nav -> androidRoutes(nav) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingOpen = intent.getStringExtra("open")
    }
}

/** الشاشات التي ما زالت خاصة بأندرويد (المواقيت والمكتبة والكتب والإعدادات…). */
private fun NavGraphBuilder.androidRoutes(nav: Nav) {
        composable("settings") { SettingsScreen(nav) }
        composable("sources") { SourcesScreen(nav) }
}
