@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.pager.HorizontalPager
import com.zad.muslim.data.MushafSeg
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.data.Ayah
import com.zad.muslim.data.MushafLine
import com.zad.muslim.data.UserDb
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.Naskh
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PAGES = 604
private const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

/**
 * المصحف على هيئة صفحات مصحف المدينة: ٦٠٤ صفحات، ١٥ سطراً، بنص مجمع الملك فهد وخطه.
 * السحب أفقياً للتنقل بين الصفحات، والضغط على الصفحة يُظهر شريط الأدوات، والضغط على كلمة يفتح الآية (تفسير، ترجمة، علامة، مشاركة).
 */
@Composable
fun MushafScreen(nav: Nav, startPage: Int, highlightSurah: Int = 0, highlightAyah: Int = 0) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val pager = rememberPagerState(initialPage = (startPage - 1).coerceIn(0, PAGES - 1)) { PAGES }
    val scope = rememberCoroutineScope()
    var toolbar by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Ayah?>(null) }
    var shareAyah by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var hl by remember { mutableStateOf(if (highlightSurah > 0) highlightSurah to highlightAyah else null) }
    var pickSurah by remember { mutableStateOf(false) }
    var marks by remember { mutableStateOf(user.bookmarks().map { it.first }.toSet()) }

    // آخر موضع قراءة وتسجيل الورد اليومي
    LaunchedEffect(Unit) {
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { i ->
            val first = withContext(Dispatchers.IO) { repo.firstAyahOfPage(i + 1) }
            if (first != null) { app.prefs.lastSurah = first.surah; app.prefs.lastAyah = first.ayah }
            withContext(Dispatchers.IO) { user.markPage(i + 1) }
        }
    }
    DisposableEffect(Unit) { onDispose { app.refresh() } }

    val page = pager.currentPage + 1
    val first = remember(page) { repo.firstAyahOfPage(page) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { i ->
                MushafPageView(i + 1, hl, marks, onTapPage = { toolbar = !toolbar }, onTapAyah = { s, a ->
                    hl = s to a
                    selected = repo.ayah(s * 1000 + a)
                }, onLongAyah = { s, a ->
                    // ضغط مطوّل على الآية: مشاركتها كصورة أو نص
                    hl = s to a
                    shareAyah = s to a
                })
            }
        }

        // شريط الأدوات العلوي (يظهر بالضغط على الصفحة)
        AnimatedVisibility(toolbar, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Surface(Modifier.padding(10.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 6.dp) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع", "Back")) }
                        TextButton(onClick = { pickSurah = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)) {
                            Text(first?.let { tr("سورة ${repo.surah(it.surah).name}", "Surah ${repo.surah(it.surah).nameEn}") } ?: "", style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.Filled.ArrowDropDown, null)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { nav.go("search") }) { Icon(Icons.Filled.Search, tr("بحث", "Search")) }
                        val pageMarked = first != null && first.id in marks
                        IconButton(onClick = {
                            first?.let { a -> user.toggleBookmark(a.id, "سورة ${repo.surah(a.surah).name} – الصفحة ${Arabic.digits(page)}"); marks = user.bookmarks().map { it.first }.toSet() }
                        }) { Icon(if (pageMarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, tr("علامة على الصفحة", "Bookmark page")) }
                        IconButton(onClick = { first?.let { nav.go("reader_list/${it.surah}?ayah=${it.ayah}") } }) {
                            Icon(Icons.AutoMirrored.Filled.ViewList, tr("عرض الآيات مع الترجمة", "Verse list with translation"))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(tr("صفحة", "Page") + " ${Arabic.digits(page)}", style = MaterialTheme.typography.labelLarge)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Slider(value = page.toFloat(), onValueChange = { v -> scope.launch { pager.scrollToPage(v.toInt().coerceIn(1, PAGES) - 1) } },
                                valueRange = 1f..PAGES.toFloat(), modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold))
                        }
                        Text(tr("الجزء", "Juz") + " ${Arabic.digits(first?.juz ?: 1)}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    selected?.let { a -> AyahSheet(a) { selected = null; marks = user.bookmarks().map { it.first }.toSet() } }
    shareAyah?.let { (s, a) -> AyahShareSheet(s, a) { shareAyah = null; hl = null } }

    if (pickSurah) {
        AlertDialog(onDismissRequest = { pickSurah = false }, confirmButton = { TextButton(onClick = { pickSurah = false }) { Text(tr("إغلاق", "Close")) } },
            title = { Text(tr("انتقل إلى سورة", "Go to surah")) },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(repo.surahs) { s ->
                        Row(Modifier.fillMaxWidth().clickable {
                            pickSurah = false; hl = null
                            scope.launch { pager.scrollToPage(repo.pageOf(s.id, 1) - 1) }
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            NumberBadge(Arabic.digits(s.id)); Spacer(Modifier.width(10.dp))
                            Text(tr("سورة ${s.name}", "${s.nameEn} – ${s.name}"), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            })
    }
}

@Composable
private fun MushafPageView(page: Int, hl: Pair<Int, Int>?, marks: Set<Int>, onTapPage: () -> Unit, onTapAyah: (Int, Int) -> Unit, onLongAyah: (Int, Int) -> Unit) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val lines = remember(page) { repo.mushafPage(page) }
    val first = remember(page) { repo.firstAyahOfPage(page) }
    val ink = MaterialTheme.colorScheme.onBackground
    val hlColor = MaterialTheme.colorScheme.secondaryContainer
    val markColor = Gold.copy(alpha = 0.22f)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val noRipple = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { onTapPage() }.padding(horizontal = 10.dp, vertical = 4.dp)) {
        // ترويسة الصفحة: الجزء والحزب يميناً، واسم السورة يساراً
        if (first != null) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            val q = (first.rub - 1) % 4
            Text(tr("الجزء", "Juz") + " ${Arabic.digits(first.juz)}" + if (q == 0) " • ${tr("الحزب", "Hizb")} ${Arabic.digits(first.hizb)}" else " (${Arabic.digits(q)}/٤ ${tr("الحزب", "Hizb")} ${Arabic.digits(first.hizb)})",
                style = TextStyle(fontFamily = Naskh, fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(tr("سورة ${repo.surah(first.surah).name}", "Surah ${repo.surah(first.surah).nameEn}"), style = TextStyle(fontFamily = Naskh, fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // بعض الأجهزة (مثل vivo) قد تعطي قيوداً غير متوقعة للصفحة؛ نعتمد اتجاه الشاشة نفسه أيضاً
            val cfg = LocalConfiguration.current
            val landscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp > cfg.screenHeightDp ||
                (maxHeight != Dp.Infinity && maxWidth > maxHeight)
            val slots = if (page <= 2) 15 else lines.size.coerceAtLeast(15)
            val widthPx = with(density) { maxWidth.toPx() }
            val base = 20f
            val baseStyle = TextStyle(fontFamily = QuranFont, fontSize = base.sp)
            val gap0 = with(density) { (base * 0.28f).sp.toPx() }
            // عرض كل كلمة بالحجم الأساسي (مرة واحدة للصفحة)
            val wordW = remember(page) {
                lines.filter { it.type == "text" }.associate { l ->
                    l.line to l.segs.map { sg -> sg.text.split(' ').map { measurer.measure(it, baseStyle, softWrap = false, maxLines = 1).size.width.toFloat() } }
                }
            }
            val natural = remember(page) { wordW.mapValues { (_, segs) -> val ws = segs.flatten(); ws.sum() + gap0 * (ws.size - 1) } }
            val maxNat = natural.values.maxOrNull() ?: 1f
            val byWidth = base * widthPx * 0.985f / maxNat
            // حجم الخط الذي تتسع به الأسطر الخمسة عشر كما في المطبوع
            val exactSp = if (landscape) minOf(byWidth, 64f) else {
                val lineHpx = with(density) { (maxHeight / slots).toPx() }
                minOf(byWidth, with(density) { (lineHpx * 0.50f).toSp().value }, 34f)
            }
            // «حجم خط المصحف» في الإعدادات: الحجم الافتراضي (٢٦) يطابق المطبوع، وما فوقه يكبّر الخط داخل الصفحة نفسها
            val enlarge = (app.prefs.quranFont / 26f).coerceAtLeast(1f)
            val reflow = !landscape && enlarge > 1.02f
            val word: @Composable (String, MushafSeg, Float) -> Unit = { w, sg, sp ->
                MushafWord(w, sg, sp, ink, hl, marks, hlColor, markColor, noRipple, onTapAyah, onLongAyah)
            }
            if (!reflow) {
                // مطابق للمطبوع: ١٥ سطراً بالكلمات نفسها (في الوضع الأفقي بخط أكبر مع التمرير للأسفل)
                val f = exactSp
                val scale = f / base
                val justified = natural.mapValues { (_, w) -> page > 2 && w * scale >= widthPx * 0.62f }
                val lineH = if (landscape) with(density) { (f * 1.95f).sp.toDp() } else maxHeight / slots
                val gapDp = with(density) { (gap0 * scale).toDp() }
                val col = if (landscape) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()
                Column(col, verticalArrangement = if (page <= 2 && !landscape) Arrangement.Center else Arrangement.Top) {
                    lines.forEach { l ->
                        Box(Modifier.fillMaxWidth().height(lineH), contentAlignment = Alignment.Center) {
                            when (l.type) {
                                "header" -> SurahHeader(repo.surah(l.surah).name, f)
                                "basmala" -> Text(BASMALA, style = TextStyle(fontFamily = QuranFont, fontSize = f.sp, color = ink), maxLines = 1)
                                else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = if (justified[l.line] == true) Arrangement.SpaceBetween else Arrangement.spacedBy(gapDp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    l.segs.forEach { sg -> sg.text.split(' ').forEach { w -> word(w, sg, f) } }
                                }
                            }
                        }
                    }
                }
            } else {
                // الخط المكبّر: الصفحة نفسها بآياتها، والكلمات تلتف على أسطر أكثر، وتُمرَّر للأسفل
                val f = exactSp * enlarge
                val scale = f / base
                val gapPx = gap0 * scale
                val gapDp = with(density) { gapPx.toDp() }
                val rowH = with(density) { (f * 1.9f).sp.toDp() }
                // نقسّم الصفحة إلى فقرات: نص متصل، أو ترويسة سورة، أو بسملة
                val blocks = remember(page, f, widthPx) {
                    val out = mutableListOf<Pair<MushafLine?, List<List<W>>>>()
                    var para = mutableListOf<W>()
                    fun flush() {
                        if (para.isEmpty()) return
                        val rows = mutableListOf<List<W>>(); var row = mutableListOf<W>(); var used = 0f
                        para.forEach { w ->
                            val need = if (row.isEmpty()) w.w else used + gapPx + w.w
                            if (need > widthPx * 0.985f && row.isNotEmpty()) { rows += row; row = mutableListOf(w); used = w.w } else { row += w; used = need }
                        }
                        if (row.isNotEmpty()) rows += row
                        out += null to rows; para = mutableListOf()
                    }
                    lines.forEach { l ->
                        if (l.type == "text") l.segs.forEachIndexed { si, sg ->
                            sg.text.split(' ').forEachIndexed { wi, t -> para += W(t, sg, (wordW[l.line]?.get(si)?.get(wi) ?: 0f) * scale) }
                        } else { flush(); out += l to emptyList() }
                    }
                    flush(); out
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Surface(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp), shape = RoundedCornerShape(50), color = Gold.copy(alpha = 0.22f)) {
                        Text(tr("الخط مكبّر • الأسطر لا تطابق المطبوع", "Large text • lines differ from the printed page"),
                            Modifier.padding(horizontal = 14.dp, vertical = 4.dp), style = TextStyle(fontFamily = Naskh, fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurface)
                    }
                    blocks.forEach { (l, rows) ->
                        when (l?.type) {
                            "header" -> Box(Modifier.fillMaxWidth().height(with(density) { (f * 2.3f).sp.toDp() }), contentAlignment = Alignment.Center) { SurahHeader(repo.surah(l.surah).name, f * 0.85f) }
                            "basmala" -> Box(Modifier.fillMaxWidth().height(rowH), contentAlignment = Alignment.Center) {
                                Text(BASMALA, style = TextStyle(fontFamily = QuranFont, fontSize = f.sp, color = ink), maxLines = 1)
                            }
                            else -> rows.forEachIndexed { ri, row ->
                                val last = ri == rows.lastIndex
                                Row(Modifier.fillMaxWidth().height(rowH), horizontalArrangement = if (last) Arrangement.spacedBy(gapDp, Alignment.Start) else Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically) { row.forEach { word(it.text, it.seg, f) } }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        Text(Arabic.digits(page), Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.Center,
            style = TextStyle(fontFamily = Naskh, fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class W(val text: String, val seg: MushafSeg, val w: Float)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MushafWord(w: String, sg: MushafSeg, sp: Float, ink: Color, hl: Pair<Int, Int>?, marks: Set<Int>, hlColor: Color, markColor: Color,
                       noRipple: MutableInteractionSource, onTapAyah: (Int, Int) -> Unit, onLongAyah: (Int, Int) -> Unit) {
    val isHl = hl != null && hl.first == sg.surah && hl.second == sg.ayah
    val isMark = (sg.surah * 1000 + sg.ayah) in marks
    Text(w, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = QuranFont, fontSize = sp.sp, color = ink, textAlign = TextAlign.Center),
        modifier = Modifier
            .background(if (isHl) hlColor else if (isMark) markColor else Color.Transparent, RoundedCornerShape(4.dp))
            .combinedClickable(interactionSource = noRipple, indication = null, onLongClick = { onLongAyah(sg.surah, sg.ayah) }) { onTapAyah(sg.surah, sg.ayah) })
}

@Composable
private fun SurahHeader(name: String, fontSp: Float) {
    Box(Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.86f).border(1.4.dp, Gold, RoundedCornerShape(10.dp))
        .background(Gold.copy(alpha = 0.10f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StarOrnament(12.dp); Spacer(Modifier.width(14.dp))
            Text("سورة $name", style = TextStyle(fontFamily = Naskh, fontWeight = FontWeight.Bold, fontSize = (fontSp * 0.9f).sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp)); StarOrnament(12.dp)
        }
    }
}

/** بطاقة مشاركة آية أو آيات متصلة بنصها في مصحف المدينة ومرجعها. */
internal fun ayahCard(ayahs: List<Ayah>, surahName: String): ShareCard {
    val a = ayahs.first(); val b = ayahs.last()
    val nums = if (a.ayah == b.ayah) Arabic.digits(a.ayah) else "${Arabic.digits(a.ayah)}–${Arabic.digits(b.ayah)}"
    val ref = "سورة $surahName، ${if (a.ayah == b.ayah) "الآية" else "الآيات"} $nums"
    return ShareCard("آية", ayahs.joinToString(" ") { it.text + Arabic.ayahMark(it.ayah) }, "سورة $surahName • $nums", quran = true,
        plain = "﴿${ayahs.joinToString(" ") { Arabic.quranForExport(it.text) + " (" + Arabic.digits(it.ayah) + ")" }}﴾\n[$ref]")
}

/** مشاركة الآية مع إمكانية ضمّ ما قبلها وما بعدها (حتى ١٠ آيات)، أدباً مع النص وحفظاً لسياقه. */
@Composable
internal fun AyahShareSheet(surah: Int, ayah: Int, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val sur = remember(surah) { repo.surah(surah) }
    var before by remember { mutableIntStateOf(0) }
    var after by remember { mutableIntStateOf(0) }
    val first = (ayah - before).coerceAtLeast(1); val last = (ayah + after).coerceAtMost(sur.ayahCount)
    val card = remember(first, last) { ayahCard((first..last).mapNotNull { repo.ayah(surah * 1000 + it) }, sur.name) }
    val total = last - first + 1
    ShareSheet(card, onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { before++ }, enabled = first > 1 && total < 10, modifier = Modifier.weight(1f)) { Text("+ آية قبلها") }
                OutlinedButton(onClick = { after++ }, enabled = last < sur.ayahCount && total < 10, modifier = Modifier.weight(1f)) { Text("+ آية بعدها") }
            }
            if (before + after > 0) TextButton(onClick = { before = 0; after = 0 }) { Text("الآية وحدها") }
            Text("يُستحسن أن تُشارك الآية مع ما يتمّ به معناها من الآيات المتصلة بها.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
