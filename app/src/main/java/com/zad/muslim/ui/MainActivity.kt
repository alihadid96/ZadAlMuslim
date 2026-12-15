@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.Prefs
import com.zad.muslim.data.Repo
import com.zad.muslim.ui.screens.*
import com.zad.muslim.ui.theme.ZadTheme
import com.zad.muslim.util.L
import com.zad.muslim.util.TimeFmt
import com.zad.muslim.util.tr
import kotlin.concurrent.thread

/** حالة عامة بسيطة تُحدّث الواجهة عند تغيير الإعدادات. */
class AppState(val prefs: Prefs) {
    var theme by mutableStateOf(prefs.theme)
    var textScale by mutableFloatStateOf(prefs.textScale)
    var quranSize by mutableIntStateOf(prefs.quranFont)
    var tick by mutableIntStateOf(0)
    init { syncGlobals() }
    private fun syncGlobals() { L.en = prefs.lang == "en"; TimeFmt.h12 = prefs.use12h }
    fun refresh() { theme = prefs.theme; textScale = prefs.textScale; quranSize = prefs.quranFont; syncGlobals(); tick++ }
}

val LocalApp = staticCompositionLocalOf<AppState> { error("no app state") }
val LocalRepo = staticCompositionLocalOf<Repo> { error("no repo") }

class Nav(val c: NavHostController) {
    fun back() { c.popBackStack() }
    fun go(route: String) = c.navigate(route) { launchSingleTop = true }
    fun tab(route: String) {
        // «الرئيسية» هي شاشة البداية: الحالة المحفوظة باسمها هي حالة التبويب الذي غادرناه،
        // فاستعادتها كانت تُرجع ذلك التبويب ويبدو الزر وكأنه لا يعمل. نرجع إليها مباشرة.
        if (route == "home") {
            if (!c.popBackStack("home", inclusive = false)) c.navigate("home") { launchSingleTop = true }
            return
        }
        c.navigate(route) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true; restoreState = true
        }
    }
    fun reader(surah: Int, ayah: Int = 1) = go("reader/$surah?ayah=$ayah")
}

class MainActivity : ComponentActivity() {
    @Volatile private var ready = false
    private var pendingOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !ready }
        thread { runCatching { ContentDb.get(applicationContext) }; ready = true }
        enableEdgeToEdge()
        pendingOpen = intent?.getStringExtra("open")
        val prefs = Prefs(this)
        val state = AppState(prefs)
        // شاشة البداية المتحركة عند الفتح العادي فقط (لا تؤخر الفتح من إشعار أو بعد تدوير الشاشة)
        val showIntro = savedInstanceState == null && pendingOpen == null
        setContent {
            var intro by rememberSaveable { mutableStateOf(showIntro) }
            ZadTheme(state.theme, state.textScale, state.quranSize) {
                CompositionLocalProvider(LocalLayoutDirection provides (if (L.en) LayoutDirection.Ltr else LayoutDirection.Rtl), LocalApp provides state, LocalRepo provides remember { Repo(applicationContext) }) {
                    Box(Modifier.fillMaxSize()) {
                        ZadRoot(pendingOpen) { pendingOpen = null }
                        if (intro) IntroSplash { intro = false }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingOpen = intent.getStringExtra("open")
    }
}

private data class Tab(val route: String, val ar: String, val en: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val label get() = tr(ar, en)
}

private val tabs = listOf(
    Tab("home", "الرئيسية", "Home", Icons.Filled.Home),
    Tab("quran", "القرآن", "Quran", Icons.Filled.AutoStories),
    Tab("azkar", "الأذكار", "Adhkar", Icons.Filled.Spa),
    Tab("hadith", "الحديث", "Hadith", Icons.AutoMirrored.Filled.MenuBook),
    Tab("more", "المزيد", "More", Icons.Filled.GridView),
)

private val allowedPrefixes = listOf("home", "quran", "reader", "reader_list", "mushaf", "azkar", "azkar_q", "zikr", "hadith", "topics", "topic", "asma", "prayer", "location",
    "qibla", "calendar", "imsakiya", "qada", "sahw_safar", "search", "favorites", "tasbeeh", "tasks", "stats", "settings", "sources", "more", "lib", "books", "book", "contact")

@Composable
fun ZadRoot(open: String?, consumed: () -> Unit) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    LaunchedEffect(open) {
        when (open) {
            "azkar_morning" -> runCatching { nav.go("azkar/1") }
            "azkar_evening" -> runCatching { nav.go("azkar/2") }
            "prayer" -> runCatching { nav.go("prayer") }
            else -> if (open != null && open.startsWith("route:")) {
                val r = open.removePrefix("route:")
                // الرابط قد يأتي من تطبيق آخر (النشاط مُصدَّر): نقبل المسارات المعروفة فقط، ونتجاهل المشوَّه بدل أن ينهار التطبيق
                if (r.length <= 300 && !r.contains("..") && allowedPrefixes.any { r == it || r.startsWith("$it/") || r.startsWith("$it?") })
                    runCatching { nav.go(r) }
            }
        }
        if (open != null) consumed()
    }
    Scaffold(
        bottomBar = {
            if (route in tabs.map { it.route }) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route, onClick = { nav.tab(t.route) },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        NavHost(controller, startDestination = "home", modifier = Modifier.padding(bottom = pad.calculateBottomPadding()).consumeWindowInsets(PaddingValues(bottom = pad.calculateBottomPadding()))) {
            composable("home") { HomeScreen(nav) }
            composable("quran") { QuranIndexScreen(nav) }
            composable("reader/{surah}?ayah={ayah}", arguments = listOf(
                navArgument("surah") { type = NavType.IntType },
                navArgument("ayah") { type = NavType.IntType; defaultValue = 1 },
            )) { e ->
                // المصحف بصفحاته: يفتح على صفحة الآية المطلوبة مع تمييزها
                val s = e.arguments!!.getInt("surah"); val a = e.arguments!!.getInt("ayah")
                val r = LocalRepo.current
                MushafScreen(nav, remember(s, a) { r.pageOf(s, a) }, s, if (a > 1) a else 0)
            }
            composable("reader_list/{surah}?ayah={ayah}", arguments = listOf(
                navArgument("surah") { type = NavType.IntType },
                navArgument("ayah") { type = NavType.IntType; defaultValue = 1 },
            )) { e -> ReaderScreen(nav, e.arguments!!.getInt("surah"), e.arguments!!.getInt("ayah")) }
            composable("mushaf/{page}", arguments = listOf(navArgument("page") { type = NavType.IntType })) { e -> MushafScreen(nav, e.arguments!!.getInt("page")) }
            composable("azkar") { AzkarGroupsScreen(nav) }
            composable("azkar_q/{q}") { e -> AzkarGroupsScreen(nav, e.arguments?.getString("q") ?: "") }
            composable("azkar/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> AzkarScreen(nav, e.arguments!!.getInt("id")) }
            composable("zikr/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> ZikrSingleScreen(nav, e.arguments!!.getInt("id")) }
            composable("hadith") { HadithHomeScreen(nav) }
            composable("hadith/list/{coll}?topic={topic}", arguments = listOf(
                navArgument("coll") { type = NavType.StringType },
                navArgument("topic") { type = NavType.StringType; nullable = true; defaultValue = null },
            )) { e -> HadithListScreen(nav, e.arguments!!.getString("coll")!!, e.arguments!!.getString("topic")) }
            composable("hadith/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> HadithDetailScreen(nav, e.arguments!!.getInt("id")) }
            composable("topics/{section}", arguments = listOf(navArgument("section") { type = NavType.StringType })) { e -> TopicsScreen(nav, e.arguments!!.getString("section")!!) }
            composable("topic/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> TopicDetailScreen(nav, e.arguments!!.getInt("id")) }
            composable("asma") { AsmaScreen(nav) }
            composable("asma/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> AsmaDetailScreen(nav, e.arguments!!.getInt("id")) }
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
    }
}
