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
import com.zad.muslim.data.BooksRepo
import com.zad.muslim.data.ContentRepo
import com.zad.muslim.data.DataPacks
import com.zad.muslim.data.HadithLib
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

/** قاعدة مضمّنة في حزمة التطبيق (القواعد نفسها التي في أندرويد، مفكوكة مسبقاً). */
private fun bundled(name: String): IosSqlDb? = NSBundle.mainBundle.pathForResource(name, ofType = "db")?.let { IosSqlDb(it) }

private val contentDb: IosSqlDb by lazy { bundled("zad") ?: error("zad.db not found in the app bundle") }
private val ibnKathirDb: IosSqlDb? by lazy { bundled("ibnkathir") }
private val libDb: IosSqlDb by lazy { bundled("hadith_library") ?: error("hadith_library.db not found in the app bundle") }
private val sharhDb: IosSqlDb? by lazy { bundled("hadith_sharh") }
private val booksDb: IosSqlDb by lazy { bundled("books") ?: error("books.db not found in the app bundle") }

/** على iOS كل القواعد جاهزة داخل الحزمة، فلا تفعيل ولا فك عند أول استخدام. */
private object IosPacks : DataPacks {
    private val lib by lazy { HadithLib({ libDb }, { sharhDb }) }
    private val books by lazy { BooksRepo { booksDb } }
    override fun libReady() = true
    override fun installLib(onProgress: (Float) -> Unit) = onProgress(1f)
    override fun lib() = lib
    override fun sharhReady() = sharhDb != null
    override fun installSharh(onProgress: (Float) -> Unit) = onProgress(1f)
    override fun books() = books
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
private val repo by lazy { ContentRepo({ contentDb }, { ibnKathirDb }) }
private val user by lazy { ZadUserData({ userDb }) }

/** مسارات الشاشات التي لم تُنقل بعد إلى الكود المشترك: تُعرض مكانها شاشة «قيد النقل». */
private val pendingRoutes = listOf("settings", "sources")

private fun NavGraphBuilder.iosRoutes(nav: Nav) {
    for (r in pendingRoutes) {
        // معاملات ما بعد «?» اختيارية، فتُعرَّف نصاً يقبل الغياب حتى يطابق المسارُ دون قيمها
        val optional = r.substringAfter('?', "").let { q -> Regex("\\{(\\w+)}").findAll(q).map { it.groupValues[1] }.toList() }
        composable(r, arguments = optional.map { a -> navArgument(a) { type = NavType.StringType; nullable = true; defaultValue = null } }) {
            ZadScaffold(tr("قريباً", "Coming soon"), nav) { pad -> Box(Modifier.padding(pad)) { ComingSoon() } }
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
    remember {
        SharedLang.english = { L.en }
        AppHooks.ibnKathirReady = { ibnKathirDb != null }
        0
    }
    val route = remember { launchRoute() }
    var open by remember { mutableStateOf(route?.let { "route:$it" }) }
    ZadAppContent(
        state = state,
        repo = repo,
        user = user,
        packs = IosPacks,
        open = open,
        consumed = { open = null },
        showIntro = route == null,
        platformRoutes = { nav -> iosRoutes(nav) },
    )
}
