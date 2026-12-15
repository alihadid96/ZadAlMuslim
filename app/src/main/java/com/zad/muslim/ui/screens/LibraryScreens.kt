@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.zad.muslim.data.*
import com.zad.muslim.ui.*
import com.zad.muslim.util.Arabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun rememberLib(): HadithLib? {
    val ctx = LocalContext.current
    var lib by remember { mutableStateOf(if (HadithLibDb.ready(ctx)) HadithLib(ctx) else null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (lib == null) withContext(Dispatchers.IO) {
            runCatching { HadithLibDb.install(ctx) { progress = it } }.onFailure { error = it.message }
            if (HadithLibDb.ready(ctx)) lib = HadithLib(ctx)
        }
    }
    if (lib == null) {
        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            StarOrnament(48.dp)
            Spacer(Modifier.height(16.dp))
            Text("تجهيز المكتبة الحديثية لأول مرة…", style = MaterialTheme.typography.titleMedium)
            Text("تُفك قاعدة الكتب الستة (نحو ٧٠ م.ب) من داخل التطبيق، دون إنترنت، مرة واحدة فقط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
            error?.let { Text("تعذّر التجهيز: $it", color = MaterialTheme.colorScheme.error) }
        }
    }
    return lib
}

@Composable
fun gradeColor(cat: String): Color = when (cat) {
    "sahihain" -> MaterialTheme.colorScheme.secondary
    "sahih" -> Color(0xFF2E7D5B)
    "hasan" -> Color(0xFF2C7DA0)
    "daif" -> Color(0xFFC77700)
    "daif_jiddan", "mawdu" -> Color(0xFFB3261E)
    else -> MaterialTheme.colorScheme.outline
}

@Composable
fun GradeBadge(cat: String) {
    val c = gradeColor(cat)
    Text(HadithLib.gradeLabel(cat), style = MaterialTheme.typography.labelSmall, color = c,
        modifier = Modifier.background(c.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
}

// ------------------------------------------------------------------ الصفحة الرئيسية للمكتبة
@Composable
fun LibraryHomeScreen(nav: Nav) {
    ZadScaffold(com.zad.muslim.util.tr("المكتبة الحديثية – الكتب الستة", "Hadith library – The Six Books"), nav, actions = {
        IconButton(onClick = { nav.go("lib/search") }) { Icon(Icons.Filled.Search, "بحث") }
        IconButton(onClick = { nav.go("lib/report") }) { Icon(Icons.Filled.Info, "تقرير المكتبة") }
    }) { pad ->
        Box(Modifier.padding(pad)) { LibraryHomeContent(nav) }
    }
}

@Composable
fun LibraryHomeContent(nav: Nav) {
    val lib = rememberLib() ?: return
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Surface(onClick = { nav.go("lib/search") }, modifier = Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f))) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null); Spacer(Modifier.width(10.dp))
                    Text("ابحث في الكتب الستة: نص، راوٍ، رقم، كتاب أو باب…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(lib.collections) { c ->
            ListRow(c.name, "${Arabic.digits(c.records)} رواية • ${Arabic.digits(c.books)} كتاباً" + (if (c.chapters > 0) " • ${Arabic.digits(c.chapters)} باباً" else "") + "\n${c.numbering}",
                leading = { StarOrnament(30.dp, MaterialTheme.colorScheme.secondary) }, onClick = { nav.go("lib/coll/${c.id}") })
        }
        item {
            NoticeCard("النصوص كاملة بالإسناد دون اختصار. أحاديث الصحيحين تُصنف «في الصحيحين»، وأحاديث السنن الأربعة تُعرض بأحكام المحققين منسوبةً إليهم، ولا يُحكم على حديث دون مرجع.", Modifier.padding(16.dp))
        }
    }
}

// ------------------------------------------------------------------ كتب المصنَّف
@Composable
fun LibraryCollectionScreen(nav: Nav, coll: String) {
    ZadScaffold(HadithLib.NAMES[coll] ?: "", nav, actions = { IconButton(onClick = { nav.go("lib/search?coll=$coll") }) { Icon(Icons.Filled.Search, "بحث") } }) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val c = remember { lib.collections.first { it.id == coll } }
            val books = remember { lib.books(coll) }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(c.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        Text("الترقيم: ${c.numbering}", style = MaterialTheme.typography.bodySmall)
                        Text("الشرح المرافق: ${c.sharhTitle} – ${c.sharhAuthor}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (c.chapters == 0) Text("الأبواب غير متوفرة لهذا الكتاب في المصادر الرقمية المفتوحة؛ تُعرض الأحاديث تحت كتبها.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(books) { b ->
                    ListRow(b.title, "${Arabic.digits(b.records)} رواية • ${Arabic.digits(b.first)} – ${Arabic.digits(b.last)}",
                        leading = { NumberBadge(Arabic.digits(b.num)) },
                        onClick = { nav.go(if (c.chapters > 0) "lib/book/${b.id}?abwab=1" else "lib/book/${b.id}") })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ أبواب الكتاب أو أحاديثه
@Composable
fun LibraryBookScreen(nav: Nav, bookId: Int, showAbwab: Boolean) {
    var title by remember { mutableStateOf("") }
    ZadScaffold(title, nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val book = remember { lib.book(bookId) }
            LaunchedEffect(book) { title = book?.title ?: "" }
            if (showAbwab) {
                val chapters = remember { lib.chapters(bookId) }
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    itemsIndexed(chapters) { i, ch ->
                        ListRow(ch.title, "${Arabic.digits(ch.records)} رواية", leading = { NumberBadge(Arabic.digits(i + 1)) }, onClick = { nav.go("lib/chapter/${ch.id}") })
                    }
                }
            } else PagedHadithList(nav, lib) { off, lim -> lib.byBook(bookId, off, lim) }
        }
    }
}

@Composable
fun LibraryChapterScreen(nav: Nav, chapterId: Int) {
    var title by remember { mutableStateOf("") }
    ZadScaffold(title, nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            LaunchedEffect(chapterId) { title = lib.chapter(chapterId)?.title ?: "" }
            PagedHadithList(nav, lib) { off, lim -> if (off == 0) lib.byChapter(chapterId) else emptyList() }
        }
    }
}

@Composable
private fun PagedHadithList(nav: Nav, lib: HadithLib, header: (@Composable () -> Unit)? = null, load: (Int, Int) -> List<LibHadith>) {
    val items = remember { mutableStateListOf<LibHadith>() }
    var end by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun more() {
        if (loading || end) return
        loading = true
        scope.launch {
            val page = withContext(Dispatchers.IO) { load(items.size, 50) }
            if (page.size < 50) end = true
            items.addAll(page); loading = false
        }
    }
    LaunchedEffect(Unit) { more() }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        if (header != null) item { header() }
        itemsIndexed(items, key = { _, h -> h.id }) { i, h ->
            if (i >= items.size - 10) LaunchedEffect(items.size) { more() }
            HadithRow(nav, h)
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        if (end && items.isEmpty()) item { EmptyState("لا توجد نتائج") }
    }
}

@Composable
fun HadithRow(nav: Nav, h: LibHadith) {
    ListRow(
        "${HadithLib.SHORT[h.collection]} ${Arabic.digits(h.number)}",
        (h.narrator?.let { "عن $it: " } ?: "") + (h.text?.let { Arabic.stripTashkeel(it).take(160) } ?: "النص غير متوفر في المصدر"),
        trailing = { GradeBadge(h.gradeSummary) },
        onClick = { nav.go("lib/h/${h.id}") },
    )
}

// ------------------------------------------------------------------ صفحة الحديث
@Composable
fun LibraryHadithScreen(nav: Nav, id: Int) {
    val ctx = LocalContext.current
    ZadScaffold(com.zad.muslim.util.tr("حديث", "Hadith"), nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val h = remember(id) { lib.hadith(id) } ?: run { EmptyState("غير موجود"); return@Box }
            val book = remember(id) { lib.book(h.bookId) }
            val chapter = remember(id) { h.chapterId?.let { lib.chapter(it) } }
            val grades = remember(id) { lib.grades(id) }
            val refs = remember(id) { lib.refs(id) }
            val coll = remember { lib.collections.first { it.id == h.collection } }
            var sharhReady by remember { mutableStateOf(HadithLibDb.sharhReady(ctx)) }
            var sharhProgress by remember { mutableStateOf<Float?>(null) }
            var sharh by remember(id, sharhReady) { mutableStateOf<Pair<String, String>?>(null) }
            var showSharh by remember(id) { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            LaunchedEffect(id, sharhReady, showSharh) { if (showSharh && sharhReady) sharh = withContext(Dispatchers.IO) { lib.sharh(id) } }
            LaunchedEffect(id) { UserDb.get(ctx).addHistory("lib", h.uid, "${HadithLib.SHORT[h.collection]} ${h.number}") }
            val ref = "${coll.name}، ${book?.title ?: ""}${chapter?.let { "، ${it.title}" } ?: ""}، رقم ${h.number}"

            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${coll.name} • ${Arabic.digits(h.number)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(book?.title ?: "", style = MaterialTheme.typography.bodySmall)
                        chapter?.let { Text(it.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                    }
                    FavButton("lib", h.uid, "${HadithLib.SHORT[h.collection]} ${h.number}")
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GradeBadge(h.gradeSummary)
                    h.narrator?.let { Pill("الراوي: $it") }
                }
                if (h.narrator != null) Text("اسم الصحابي مستخرج آلياً من الإسناد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(h.text ?: "نص هذه الرواية فارغ في المصدر المعتمد ولم يُعثر عليه بمطابقة موثوقة في المصادر الأخرى.",
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
                when (h.textSource) {
                    "filled" -> NoticeCard("هذا النص فارغ في المصدر الأساسي، وأُخذ من مصدر رقمي ثانٍ بعد مطابقة موضعه بين روايتين مجاورتين متطابقتين.", Modifier.padding(top = 8.dp))
                    "secondary_unnumbered" -> NoticeCard("رواية من مصدر رقمي ثانٍ لمنطقة فارغة في المصدر الأساسي، بلا ترقيم موثق.", Modifier.padding(top = 8.dp))
                }
                if (h.number.contains("مستنتج")) NoticeCard("رقم هذه الرواية فارغ في المصدر واستُنتج من ترتيب الروايات المجاورة.", Modifier.padding(top = 8.dp))
                SourceLine("$ref\n${coll.numbering}")
                Row {
                    // مشاركة كصورة: المتن من الصحابي (يُحذف السند فقط)، والنص الكامل يبقى للنسخ والمشاركة كنص
                    ShareCardButton { hadithCard(ShareImage.fromCompanion(h.text ?: ""), h.text ?: "", ref, h.gradeSummary, grades, sahihain = h.collection in setOf("bukhari", "muslim")) }
                }

                Row {
                    if (h.seq > 1) TextButton(onClick = { lib.neighbour(h, -1)?.let { nav.c.popBackStack(); nav.go("lib/h/${it.id}") } }) { Text("السابق") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { lib.neighbour(h, 1)?.let { nav.c.popBackStack(); nav.go("lib/h/${it.id}") } }) { Text("التالي") }
                }

                OrnamentDivider()
                Text("درجة الحديث", style = MaterialTheme.typography.titleMedium)
                if (h.collection == "bukhari" || h.collection == "muslim") {
                    Text("من أحاديث ${coll.name}؛ وقد تلقت الأمة أحاديث الصحيحين بالقبول، ولا يُعرض لها حكم فردي.", style = MaterialTheme.typography.bodyMedium)
                } else if (grades.isEmpty()) {
                    Text("لم يتم التحقق من درجة هذا الحديث: لا يوجد حكم موثق في المصدر.", style = MaterialTheme.typography.bodyMedium)
                } else grades.forEach { g ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.graderAr, style = MaterialTheme.typography.titleSmall)
                            Text(g.ar ?: g.raw, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        GradeBadge(g.category)
                    }
                }
                if (grades.isNotEmpty()) Text("مصدر الأحكام: كما ينقلها sunnah.com منسوبةً إلى أصحابها. الحكم الملخص = حكم الألباني إن وُجد.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                val cross = refs.filter { it.kind != "same" }
                val same = refs.filter { it.kind == "same" }
                OrnamentDivider()
                Text("التخريج: وروده في الكتب الأخرى (${Arabic.digits(cross.size)})", style = MaterialTheme.typography.titleMedium)
                if (cross.isEmpty()) Text("لم يُعثر على رواية مشابهة في الكتب الستة الأخرى بالمطابقة الآلية.", style = MaterialTheme.typography.bodySmall)
                cross.take(15).forEach { r -> RefRow(nav, h, r) }
                Text("المطابقة آلية بحسب تشابه ألفاظ المتن، والروابط الموسومة «تخريج زبير علي زئي» منقولة من حكمه صراحة.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (same.isNotEmpty()) {
                    OrnamentDivider()
                    Text("روايات أخرى في ${coll.name} (${Arabic.digits(same.size)})", style = MaterialTheme.typography.titleMedium)
                    same.take(15).forEach { r -> RefRow(nav, h, r) }
                }

                OrnamentDivider()
                Text("الشرح", style = MaterialTheme.typography.titleMedium)
                if (!h.hasSharh) Text("لا يوجد شرح مربوط بهذه الرواية في حزمة الشروح.", style = MaterialTheme.typography.bodySmall)
                else if (!sharhReady) {
                    Text("الشرح المرافق: ${coll.sharhTitle} – ${coll.sharhAuthor}. حزمة الشروح مضمّنة في التطبيق وتحتاج تفعيلاً لمرة واحدة (نحو ١٠٥ م.ب)، دون إنترنت.", style = MaterialTheme.typography.bodySmall)
                    val p = sharhProgress
                    if (p != null) LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                    else Button(onClick = {
                        sharhProgress = 0f
                        scope.launch(Dispatchers.IO) { runCatching { HadithLibDb.installSharh(ctx) { sharhProgress = it } }; sharhReady = HadithLibDb.sharhReady(ctx); sharhProgress = null; showSharh = true }
                    }) { Text("تفعيل حزمة الشروح") }
                } else {
                    TextButton(onClick = { showSharh = !showSharh }) { Text(if (showSharh) "إخفاء الشرح" else "عرض ${coll.sharhTitle}") }
                    if (showSharh) sharh?.let { (t, body) ->
                        Text(body, style = MaterialTheme.typography.bodyLarge)
                        SourceLine("$t – ${coll.sharhAuthor} (مربوط آلياً بنص الحديث)")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RefRow(nav: Nav, base: LibHadith, r: LibRef) {
    val label = when (r.kind) { "zubair" -> "تخريج زبير علي زئي"; "same" -> "رواية أخرى"; else -> "تشابه ${Arabic.digits((r.score * 100).toInt())}٪" }
    ListRow("${HadithLib.SHORT[r.hadith.collection]} ${Arabic.digits(r.hadith.number)}", r.hadith.text?.let { Arabic.stripTashkeel(it).take(110) } ?: "",
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                TextButton(onClick = { nav.go("lib/cmp/${base.id}/${r.hadith.id}") }, contentPadding = PaddingValues(0.dp)) { Text("مقارنة", style = MaterialTheme.typography.labelMedium) }
            }
        }, onClick = { nav.go("lib/h/${r.hadith.id}") })
}

// ------------------------------------------------------------------ مقارنة الألفاظ
@Composable
fun LibraryCompareScreen(nav: Nav, a: Int, b: Int) {
    ZadScaffold(com.zad.muslim.util.tr("مقارنة ألفاظ الروايتين", "Compare wordings"), nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val ha = remember { lib.hadith(a) }; val hb = remember { lib.hadith(b) }
            if (ha?.text == null || hb?.text == null) { EmptyState("أحد النصين غير متوفر"); return@Box }
            val diff = remember { WordDiff.diff(ha.text, hb.text) }
            val hl = MaterialTheme.colorScheme.secondaryContainer
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                NoticeCard("الكلمات المظللة لم ترد في الرواية الأخرى (مقارنة بعد تجاهل التشكيل والهمزات). يشمل ذلك اختلاف الإسناد.")
                listOf(ha to diff.first, hb to diff.second).forEach { (h, words) ->
                    Spacer(Modifier.height(12.dp))
                    Text("${HadithLib.NAMES[h.collection]} ${Arabic.digits(h.number)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(buildAnnotatedString {
                            words.forEach { (w, common) ->
                                if (common) append(w) else withStyle(SpanStyle(background = hl)) { append(w) }
                                append(" ")
                            }
                        }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
                    }
                    TextButton(onClick = { nav.go("lib/h/${h.id}") }) { Text("فتح الرواية") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ البحث الحديثي الشامل
@Composable
fun LibrarySearchScreen(nav: Nav, initial: String?, initialColl: String?) {
    ZadScaffold(com.zad.muslim.util.tr("البحث في الكتب الستة", "Search the Six Books"), nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            var text by rememberSaveable { mutableStateOf(initial ?: "") }
            var mode by rememberSaveable { mutableStateOf(LibSearchMode.TEXT) }
            val colls = remember { mutableStateListOf<String>().apply { initialColl?.let { add(it) } } }
            var grade by rememberSaveable { mutableStateOf<String?>(null) }
            var anyGrader by rememberSaveable { mutableStateOf(false) }
            var multi by rememberSaveable { mutableStateOf(false) }
            val results = remember { mutableStateListOf<LibHadith>() }
            var titles by remember { mutableStateOf<List<LibTitleHit>>(emptyList()) }
            var busy by remember { mutableStateOf(false) }
            var end by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val query = LibQuery(text, mode, colls.toSet(), grade, if (anyGrader) "any" else "summary", multi)
            fun run(reset: Boolean) {
                if (busy) return
                busy = true
                scope.launch {
                    val off = if (reset) 0 else results.size
                    val (page, t) = withContext(Dispatchers.IO) {
                        runCatching { lib.search(query, off, 60) }.getOrDefault(emptyList()) to
                            (if (reset && (mode == LibSearchMode.TITLE || mode == LibSearchMode.TEXT)) runCatching { lib.titles(text) }.getOrDefault(emptyList()).filter { colls.isEmpty() || it.collection in colls } else titles)
                    }
                    if (reset) results.clear()
                    results.addAll(page); titles = t; end = page.size < 60; busy = false
                }
            }
            LaunchedEffect(text, mode, colls.toList(), grade, anyGrader, multi) {
                kotlinx.coroutines.delay(350); run(true)
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Column(Modifier.padding(12.dp)) {
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                            placeholder = { Text(when (mode) { LibSearchMode.TEXT -> "كلمات من الحديث (ضع العبارة بين «» للبحث الحرفي)"; LibSearchMode.NARRATOR -> "اسم الصحابي، مثل: أبو هريرة"; LibSearchMode.NUMBER -> "رقم الحديث"; else -> "اسم الكتاب أو الباب أو الموضوع" }) },
                            leadingIcon = { Icon(Icons.Filled.Search, null) },
                            trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Filled.Close, "مسح") } })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(LibSearchMode.TEXT to "النص", LibSearchMode.NARRATOR to "الصحابي", LibSearchMode.NUMBER to "الرقم", LibSearchMode.TITLE to "الكتاب والباب").forEach { (m, t) ->
                                FilterChip(mode == m, { mode = m }, label = { Text(t) })
                            }
                        }
                        Text("الكتب", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HadithLib.SHORT.forEach { (k, t) -> FilterChip(k in colls, { if (k in colls) colls.remove(k) else colls.add(k) }, label = { Text(t) }) }
                        }
                        Text("الدرجة", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(null, "sahihain", "sahih", "hasan", "daif", "daif_jiddan", "mawdu", "unknown").forEach { g ->
                                FilterChip(grade == g, { grade = g }, label = { Text(if (g == null) "الكل" else HadithLib.gradeLabel(g)) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(anyGrader, { anyGrader = it }); Text("الدرجة عند أي محقق (لا الحكم الملخص فقط)", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(multi, { multi = it }); Text("الأحاديث الواردة في أكثر من كتاب فقط", style = MaterialTheme.typography.bodySmall)
                        }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (text.isNotBlank()) Text("${Arabic.digits(results.size)}${if (!end) "+" else ""} رواية" + if (titles.isNotEmpty()) " • ${Arabic.digits(titles.size)} كتاباً/باباً" else "",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (titles.isNotEmpty()) {
                    item { Text("الكتب والأبواب", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp)) }
                    items(titles.take(30)) { t ->
                        ListRow(t.title, "${HadithLib.NAMES[t.collection]} • ${if (t.kind == "book") "كتاب" else "باب"}",
                            onClick = { nav.go(if (t.kind == "book") "lib/book/${t.id}" else "lib/chapter/${t.id}") })
                    }
                    item { Text("الأحاديث", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp)) }
                }
                itemsIndexed(results, key = { _, h -> h.id }) { i, h ->
                    if (i >= results.size - 10 && !end) LaunchedEffect(results.size) { run(false) }
                    HadithRow(nav, h)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ تقرير المكتبة
@Composable
fun LibraryReportScreen(nav: Nav) {
    ZadScaffold(com.zad.muslim.util.tr("تقرير اكتمال المكتبة", "Library completeness report"), nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val log = remember { lib.buildLog() }
            val sources = remember { lib.sources() }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                lib.collections.forEach { c ->
                    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text("${c.numbering}\nالروايات: ${Arabic.digits(c.records)} • آخر رقم: ${Arabic.digits(c.maxNumber)} • الكتب: ${Arabic.digits(c.books)} • الأبواب: ${if (c.chapters > 0) Arabic.digits(c.chapters) else "غير متوفرة"} • نصوص غير متوفرة: ${Arabic.digits(c.emptyTexts)}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("المصادر", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                sources.forEach { s -> SourceLine("${s[0]}: ${s[1]}\n${s[3]}") }
                Text("سجل البناء", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                Text(log, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun LibraryUidScreen(nav: Nav, uid: String) {
    ZadScaffold(com.zad.muslim.util.tr("حديث", "Hadith"), nav) { pad ->
        Box(Modifier.padding(pad)) {
            val lib = rememberLib() ?: return@Box
            val h = remember { lib.byUid(uid) }
            LaunchedEffect(h) { if (h != null) { nav.c.popBackStack(); nav.go("lib/h/${h.id}") } }
            if (h == null) EmptyState("لم يُعثر على هذه الرواية في إصدار المكتبة الحالي")
        }
    }
}
