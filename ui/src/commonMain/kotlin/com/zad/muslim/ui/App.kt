@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui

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
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import com.zad.muslim.data.ContentRepo
import com.zad.muslim.data.ZadPrefs
import com.zad.muslim.data.ZadUserData
import com.zad.muslim.ui.screens.*
import com.zad.muslim.ui.theme.ZadTheme
import com.zad.muslim.util.L
import com.zad.muslim.util.TimeFmt
import com.zad.muslim.util.tr
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** حالة عامة بسيطة تُحدّث الواجهة عند تغيير الإعدادات. */
class AppState(val prefs: ZadPrefs) {
    var theme by mutableStateOf(prefs.theme)
    var textScale by mutableFloatStateOf(prefs.textScale)
    var quranSize by mutableIntStateOf(prefs.quranFont)
    var tick by mutableIntStateOf(0)
    init { syncGlobals() }
    private fun syncGlobals() { L.en = prefs.lang == "en"; TimeFmt.h12 = prefs.use12h }
    fun refresh() { theme = prefs.theme; textScale = prefs.textScale; quranSize = prefs.quranFont; syncGlobals(); tick++ }
}

val LocalApp = staticCompositionLocalOf<AppState> { error("no app state") }
val LocalRepo = staticCompositionLocalOf<ContentRepo> { error("no repo") }
val LocalUser = staticCompositionLocalOf<ZadUserData> { error("no user data") }
val LocalPacks = staticCompositionLocalOf<com.zad.muslim.data.DataPacks> { error("no data packs") }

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

/** قراءة معاملات المسار (عدد صحيح، أو نص قد يكون غائباً). */
fun NavBackStackEntry.int(key: String): Int = arguments!!.read { getInt(key) }
fun NavBackStackEntry.str(key: String): String? = runCatching { arguments?.read { if (contains(key)) getString(key) else null } }.getOrNull()

/**
 * الواجهة كاملة: السمة واتجاه النص والحالة العامة، ثم الشاشات وشاشة البداية المتحركة.
 * [platformRoutes] = الشاشات التي لم تُنقل بعد إلى الكود المشترك (يضيفها كل نظام).
 */
@Composable
fun ZadAppContent(
    state: AppState,
    repo: ContentRepo,
    user: ZadUserData,
    packs: com.zad.muslim.data.DataPacks,
    open: String?,
    consumed: () -> Unit,
    showIntro: Boolean,
    platformRoutes: NavGraphBuilder.(Nav) -> Unit,
) {
    var intro by rememberSaveable { mutableStateOf(showIntro) }
    ZadTheme(state.theme, state.textScale, state.quranSize) {
        val platform = rememberZadPlatform()
        CompositionLocalProvider(
            LocalLayoutDirection provides (if (L.en) LayoutDirection.Ltr else LayoutDirection.Rtl),
            LocalApp provides state, LocalRepo provides repo, LocalUser provides user, LocalPacks provides packs, LocalPlatform provides platform,
        ) {
            Box(Modifier.fillMaxSize()) {
                ZadRoot(open, consumed, platformRoutes)
                if (intro) IntroSplash { intro = false }
            }
        }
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
fun ZadRoot(open: String?, consumed: () -> Unit, platformRoutes: NavGraphBuilder.(Nav) -> Unit) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    LaunchedEffect(open) {
        // ننتظر حتى يُركَّب مخطط التنقل (على iOS قد يصل الطلب قبله بإطار واحد)
        if (open != null) withTimeoutOrNull(3000) { controller.currentBackStackEntryFlow.first() }
        when (open) {
            "azkar_morning" -> runCatching { nav.go("azkar/1") }
            "azkar_evening" -> runCatching { nav.go("azkar/2") }
            "prayer" -> runCatching { nav.go("prayer") }
            else -> if (open != null && open.startsWith("route:")) {
                val r = open.removePrefix("route:")
                // الرابط قد يأتي من تطبيق آخر (النشاط مُصدَّر): نقبل المسارات المعروفة فقط، ونتجاهل المشوَّه بدل أن ينهار التطبيق
                if (r.length <= 300 && !r.contains("..") && allowedPrefixes.any { r == it || r.startsWith("$it/") || r.startsWith("$it?") })
                    runCatching { nav.go(r) }.onFailure { println("ZadRoot: cannot open route $r: $it") }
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
            composable("quran") { QuranIndexScreen(nav) }
            composable("reader/{surah}?ayah={ayah}", arguments = listOf(
                navArgument("surah") { type = NavType.IntType },
                navArgument("ayah") { type = NavType.IntType; defaultValue = 1 },
            )) { e ->
                // المصحف بصفحاته: يفتح على صفحة الآية المطلوبة مع تمييزها
                val s = e.int("surah"); val a = e.int("ayah")
                val r = LocalRepo.current
                MushafScreen(nav, remember(s, a) { r.pageOf(s, a) }, s, if (a > 1) a else 0)
            }
            composable("reader_list/{surah}?ayah={ayah}", arguments = listOf(
                navArgument("surah") { type = NavType.IntType },
                navArgument("ayah") { type = NavType.IntType; defaultValue = 1 },
            )) { e -> ReaderScreen(nav, e.int("surah"), e.int("ayah")) }
            composable("mushaf/{page}", arguments = listOf(navArgument("page") { type = NavType.IntType })) { e -> MushafScreen(nav, e.int("page")) }
            composable("azkar") { AzkarGroupsScreen(nav) }
            composable("azkar_q/{q}") { e -> AzkarGroupsScreen(nav, e.str("q") ?: "") }
            composable("azkar/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> AzkarScreen(nav, e.int("id")) }
            composable("zikr/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> ZikrSingleScreen(nav, e.int("id")) }
            composable("hadith") { HadithHomeScreen(nav) }
            composable("hadith/list/{coll}?topic={topic}", arguments = listOf(
                navArgument("coll") { type = NavType.StringType },
                navArgument("topic") { type = NavType.StringType; nullable = true; defaultValue = null },
            )) { e -> HadithListScreen(nav, e.str("coll")!!, e.str("topic")) }
            composable("hadith/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> HadithDetailScreen(nav, e.int("id")) }
            composable("topics/{section}", arguments = listOf(navArgument("section") { type = NavType.StringType })) { e -> TopicsScreen(nav, e.str("section")!!) }
            composable("topic/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> TopicDetailScreen(nav, e.int("id")) }
            composable("asma") { AsmaScreen(nav) }
            composable("asma/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> AsmaDetailScreen(nav, e.int("id")) }
            composable("home") { HomeScreen(nav) }
            composable("prayer") { PrayerScreen(nav) }
            composable("prayer/month") { PrayerMonthScreen(nav) }
            composable("location") { LocationScreen(nav) }
            composable("qibla") { QiblaScreen(nav) }
            composable("calendar") { CalendarScreen(nav) }
            composable("imsakiya") { ImsakiyaScreen(nav) }
            composable("qada") { QadaScreen(nav) }
            composable("search") { SearchScreen(nav) }
            composable("search/{q}") { e -> SearchScreen(nav, e.str("q") ?: "") }
            composable("favorites") { FavoritesScreen(nav) }
            composable("tasbeeh") { TasbeehScreen(nav) }
            composable("tasks") { TasksScreen(nav) }
            composable("stats") { StatsScreen(nav) }
            composable("more") { MoreScreen(nav) }
            composable("contact") { ContactScreen(nav) }
            composable("sahw_safar") { SahwSafarScreen(nav) }
            composable("lib") { LibraryHomeScreen(nav) }
            composable("lib/coll/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e -> LibraryCollectionScreen(nav, e.str("id")!!) }
            composable("lib/book/{id}?abwab={abwab}", arguments = listOf(navArgument("id") { type = NavType.IntType }, navArgument("abwab") { type = NavType.IntType; defaultValue = 0 })) { e ->
                LibraryBookScreen(nav, e.int("id"), e.int("abwab") == 1)
            }
            composable("lib/chapter/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> LibraryChapterScreen(nav, e.int("id")) }
            composable("lib/h/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e -> LibraryHadithScreen(nav, e.int("id")) }
            composable("lib/uid/{uid}", arguments = listOf(navArgument("uid") { type = NavType.StringType })) { e -> LibraryUidScreen(nav, e.str("uid")!!) }
            composable("lib/cmp/{a}/{b}", arguments = listOf(navArgument("a") { type = NavType.IntType }, navArgument("b") { type = NavType.IntType })) { e ->
                LibraryCompareScreen(nav, e.int("a"), e.int("b"))
            }
            composable("lib/search?q={q}&coll={coll}", arguments = listOf(
                navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("coll") { type = NavType.StringType; nullable = true; defaultValue = null },
            )) { e -> LibrarySearchScreen(nav, e.str("q"), e.str("coll")) }
            composable("lib/report") { LibraryReportScreen(nav) }
            composable("books/{cat}", arguments = listOf(navArgument("cat") { type = NavType.StringType })) { e -> BooksScreen(nav, e.str("cat")!!) }
            composable("book/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e -> BookTocScreen(nav, e.str("id")!!) }
            composable("book/{id}/{idx}?q={q}", arguments = listOf(
                navArgument("id") { type = NavType.StringType }, navArgument("idx") { type = NavType.IntType },
                navArgument("q") { type = NavType.StringType; nullable = true; defaultValue = null },
            )) { e -> BookSectionScreen(nav, e.str("id")!!, e.int("idx"), e.str("q")) }
    
            composable("settings") { SettingsScreen(nav) }
            composable("sources") { SourcesScreen(nav) }
            platformRoutes(nav)
        }
    }
}
