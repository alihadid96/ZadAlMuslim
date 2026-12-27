@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ios

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.zad.muslim.data.ContentRepo
import com.zad.muslim.data.IosKeyValue
import com.zad.muslim.data.IosSqlDb
import com.zad.muslim.data.ZadPrefs
import com.zad.muslim.data.ZadUserData
import com.zad.muslim.ui.*
import com.zad.muslim.util.L
import com.zad.muslim.util.SharedLang
import com.zad.muslim.util.tr
import platform.Foundation.NSBundle
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDomainMask

/** قاعدة المحتوى المضمّنة في حزمة التطبيق (zad.db نفسها التي في أندرويد). */
private val contentDb: IosSqlDb by lazy {
    val path = NSBundle.mainBundle.pathForResource("zad", ofType = "db") ?: error("zad.db not found in the app bundle")
    IosSqlDb(path)
}

/** بيانات المستخدم في مجلد المستندات (تُحفظ مع نسخ iCloud الاحتياطية للجهاز)، بجداول أندرويد نفسها. */
private val userDb: IosSqlDb by lazy {
    val dir = NSFileManager.defaultManager.URLForDirectory(NSDocumentDirectory, NSUserDomainMask, null, true, null)?.path ?: error("no documents dir")
    val db = IosSqlDb("$dir/zad_user.db")
    val fresh = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='favorite'") { 1 }.isEmpty()
    if (fresh) db.transaction { ZadUserData.create(db) }
    db
}

private val prefs by lazy { ZadPrefs(IosKeyValue()) }
private val state by lazy { AppState(prefs) }
private val repo by lazy { ContentRepo({ contentDb }) }
private val user by lazy { ZadUserData({ userDb }) }

/** مسارات الشاشات التي لم تُنقل بعد إلى الكود المشترك: تُعرض مكانها شاشة «قيد النقل». */
private val pendingRoutes = listOf(
    "prayer", "prayer/month", "location", "qibla", "calendar", "imsakiya", "qada", "sahw_safar", "search", "search/{q}",
    "favorites", "tasbeeh", "tasks", "stats", "settings", "sources", "lib", "lib/coll/{id}", "lib/book/{id}?abwab={abwab}",
    "lib/chapter/{id}", "lib/h/{id}", "lib/uid/{uid}", "lib/cmp/{a}/{b}", "lib/search?q={q}&coll={coll}", "lib/report",
    "contact", "books/{cat}", "book/{id}", "book/{id}/{idx}?q={q}",
)

private fun NavGraphBuilder.iosRoutes(nav: Nav) {
    composable("home") { IosHome(nav, more = false) }
    composable("more") { IosHome(nav, more = true) }
    for (r in pendingRoutes) {
        // معاملات ما بعد «?» اختيارية، فتُعرَّف نصاً يقبل الغياب حتى يطابق المسارُ دون قيمها
        val optional = r.substringAfter('?', "").let { q -> Regex("\\{(\\w+)}").findAll(q).map { it.groupValues[1] }.toList() }
        composable(r, arguments = optional.map { a -> navArgument(a) { type = NavType.StringType; nullable = true; defaultValue = null } }) {
            ZadScaffold(tr("قريباً", "Coming soon"), nav) { pad -> Box(Modifier.padding(pad)) { ComingSoon() } }
        }
    }
}

/** الرئيسية على iOS: أقسام التطبيق الجاهزة الآن، وتُضاف البقية مع نقلها. */
@Composable
private fun IosHome(nav: Nav, more: Boolean) {
    val tiles: List<Triple<String, ImageVector, String>> = listOf(
        Triple(tr("القرآن الكريم", "Quran"), Icons.Filled.AutoStories, "quran"),
        Triple(tr("المصحف", "Mushaf"), Icons.AutoMirrored.Filled.MenuBook, "mushaf/1"),
        Triple(tr("الأذكار والأدعية", "Adhkar"), Icons.Filled.Spa, "azkar"),
        Triple(tr("الأحاديث النبوية", "Hadith"), Icons.Filled.LocalLibrary, "hadith"),
        Triple(tr("فقه العبادات", "Fiqh of worship"), Icons.Filled.LocalLibrary, "topics/fiqh"),
        Triple(tr("العقيدة الإسلامية", "Islamic creed"), Icons.Filled.Lightbulb, "topics/aqeedah"),
        Triple(tr("تعليم المسلم الجديد", "New Muslim guide"), Icons.Filled.School, "topics/newmuslim"),
        Triple(tr("أسماء الله الحسنى", "Names of Allah"), Icons.Filled.Star, "asma"),
    )
    ZadScaffold(if (more) tr("المزيد", "More") else tr("منهل المسلم", "Manhal Al Muslim"), nav, showBack = false, brand = !more) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!more) HeroCard {
                Text(tr("مرحباً بك", "Welcome"), style = MaterialTheme.typography.headlineSmall, color = com.zad.muslim.ui.theme.Gold)
                Text(tr("القرآن والأذكار والأحاديث بين يديك دون إنترنت.", "Quran, adhkar and hadith, offline."),
                    style = MaterialTheme.typography.bodyMedium, color = com.zad.muslim.ui.theme.Ivory)
            }
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (t, ic, r) -> SectionTile(t, ic, Modifier.weight(1f)) { nav.go(r) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** مسار يُفتح مباشرة عند التشغيل: ‎-route quran (للاختبار الآلي ولقطات الشاشة). */
private fun launchRoute(): String? {
    val args = NSProcessInfo.processInfo.arguments.map { it.toString() }
    val i = args.indexOf("-route")
    val r = if (i >= 0 && i + 1 < args.size) args[i + 1] else null
    println("Manhal launch args=$args route=$r")
    return r
}

fun MainViewController() = ComposeUIViewController {
    remember { SharedLang.english = { L.en }; 0 }
    val route = remember { launchRoute() }
    var open by remember { mutableStateOf(route?.let { "route:$it" }) }
    ZadAppContent(
        state = state,
        repo = repo,
        user = user,
        open = open,
        consumed = { open = null },
        showIntro = route == null,
        platformRoutes = { nav -> iosRoutes(nav) },
    )
}
