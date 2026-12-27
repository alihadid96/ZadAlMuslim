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
        composable("home") { HomeScreen(nav) }
        composable("prayer") { PrayerScreen(nav) }
        composable("prayer/month") { PrayerMonthScreen(nav) }
        composable("location") { LocationScreen(nav) }
        composable("qibla") { QiblaScreen(nav) }
        composable("calendar") { CalendarScreen(nav) }
        composable("imsakiya") { ImsakiyaScreen(nav) }
        composable("qada") { QadaScreen(nav) }
        composable("sahw_safar") { SahwSafarScreen(nav) }
        composable("search") { SearchScreen(nav) }
        composable("search/{q}") { e -> SearchScreen(nav, e.arguments?.getString("q") ?: "") }
        composable("favorites") { FavoritesScreen(nav) }
        composable("tasbeeh") { TasbeehScreen(nav) }
        composable("tasks") { TasksScreen(nav) }
        composable("stats") { StatsScreen(nav) }
        composable("settings") { SettingsScreen(nav) }
        composable("sources") { SourcesScreen(nav) }
        composable("more") { MoreScreen(nav) }
        composable("lib") { LibraryHomeScreen(nav) }
        composable("lib/coll/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e -> LibraryCollectionScreen(nav, e.arguments!!.getString("id")!!) }
        composable("lib/book/{id}?abwab={abwab}", arguments = listOf(navArgument("id") { type = NavType.IntType }, navArgument("abwab") { type = NavType.IntType; defaultValue = 0 })) { e ->
            LibraryBookScreen(nav, e.arguments!!.getInt("id"), e.arguments!!.getInt("abwab") == 1)
        }
        composable("lib/chapter/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> LibraryChapterScreen(nav, e.arguments!!.getInt("id")) }
        composable("lib/h/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> LibraryHadithScreen(nav, e.arguments!!.getInt("id")) }
        composable("lib/uid/{uid}", arguments = listOf(navArgument("uid") { type = NavType.StringType })) { e -> LibraryUidScreen(nav, e.arguments!!.getString("uid")!!) }
        composable("lib/cmp/{a}/{b}", arguments = listOf(navArgument("a") { type = NavType.IntType }, navArgument("b") { type = NavType.IntType })) { e ->
            LibraryCompareScreen(nav, e.arguments!!.getInt("a"), e.arguments!!.getInt("b"))
        }
        composable("lib/search?q={q}&coll={coll}", arguments = listOf(
            navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("coll") { type = NavType.StringType; nullable = true; defaultValue = null },
        )) { e -> LibrarySearchScreen(nav, e.arguments!!.getString("q"), e.arguments!!.getString("coll")) }
        composable("lib/report") { LibraryReportScreen(nav) }
        composable("contact") { ContactScreen(nav) }
        composable("books/{cat}", arguments = listOf(navArgument("cat") { type = NavType.StringType })) { e -> BooksScreen(nav, e.arguments!!.getString("cat")!!) }
        composable("book/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e -> BookTocScreen(nav, e.arguments!!.getString("id")!!) }
        composable("book/{id}/{idx}?q={q}", arguments = listOf(
            navArgument("id") { type = NavType.StringType }, navArgument("idx") { type = NavType.IntType },
            navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
        )) { e -> BookSectionScreen(nav, e.arguments!!.getString("id")!!, e.arguments!!.getInt("idx"), e.arguments!!.getString("q")) }

}
