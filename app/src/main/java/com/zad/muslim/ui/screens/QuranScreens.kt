@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.data.Ayah
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.UserDb
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.LocalZadText
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QuranIndexScreen(nav: Nav) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf("") }
    var showGoto by remember { mutableStateOf(false) }
    ZadScaffold(tr("القرآن الكريم", "The Holy Quran"), nav, showBack = false, actions = {
        IconButton(onClick = { showGoto = true }) { Icon(Icons.Filled.Directions, "انتقال إلى آية") }
        IconButton(onClick = { nav.go("search") }) { Icon(Icons.Filled.Search, "بحث") }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf(tr("السور", "Surahs"), tr("الأجزاء", "Juz"), tr("الأحزاب", "Hizb"), tr("العلامات", "Bookmarks")).forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { AutoSizeText(t, MaterialTheme.typography.titleSmall, Modifier.fillMaxWidth(), maxLines = 1) })
                }
            }
            when (tab) {
                0 -> {
                    OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth().padding(12.dp), placeholder = { Text("ابحث عن سورة") },
                        leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp))
                    val nf = Arabic.normalize(filter)
                    LazyColumn {
                        items(repo.surahs.filter { nf.isEmpty() || Arabic.normalize(it.name).contains(nf) || it.id.toString() == filter.trim() }) { s ->
                            ListRow(
                                title = tr("سورة ${s.name}", "${s.id}. ${s.nameEn} – ${s.name}"),
                                subtitle = "${s.revelation} • ${Arabic.digits(s.ayahCount)} آية • الجزء ${Arabic.digits(s.firstJuz)} • ص ${Arabic.digits(s.firstPage)}",
                                leading = { NumberBadge(Arabic.digits(s.id)) },
                                onClick = { nav.reader(s.id) },
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
                1 -> {
                    val starts = remember { repo.juzStarts() }
                    LazyColumn {
                        itemsIndexed(starts) { i, a ->
                            ListRow(tr("الجزء ${Arabic.digits(i + 1)}", "Juz ${i + 1}"), "يبدأ من سورة ${repo.surah(a.surah).name} – الآية ${Arabic.digits(a.ayah)}",
                                leading = { NumberBadge(Arabic.digits(i + 1)) }, onClick = { nav.reader(a.surah, a.ayah) })
                        }
                    }
                }
                2 -> {
                    // كل حزب مستقل (٦٠ حزباً) على طريقة الأجزاء
                    val starts = remember { repo.hizbStarts().filter { (it.rub - 1) % 4 == 0 } }
                    LazyColumn {
                        items(starts) { a ->
                            ListRow(tr("الحزب ${Arabic.digits(a.hizb)}", "Hizb ${a.hizb}"),
                                tr("يبدأ من سورة ${repo.surah(a.surah).name} – الآية ${Arabic.digits(a.ayah)} • الجزء ${Arabic.digits(a.juz)}",
                                    "Starts at ${repo.surah(a.surah).name} ${a.surah}:${a.ayah} • Juz ${a.juz}"),
                                leading = { NumberBadge(Arabic.digits(a.hizb)) }, onClick = { nav.reader(a.surah, a.ayah) })
                        }
                    }
                }
                else -> {
                    val marks = remember { user.bookmarks() }
                    val notes = remember { user.notes() }
                    LazyColumn {
                        item { Text("العلامات المرجعية", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
                        if (marks.isEmpty()) item { EmptyState("لا توجد علامات بعد. اضغط على أي آية لإضافة علامة.") }
                        items(marks) { (id, label) -> ListRow(label, leading = { Icon(Icons.Filled.Bookmark, null, tint = Gold) }, onClick = { nav.reader(id / 1000, id % 1000) }) }
                        item { Text("ملاحظاتي على الآيات", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp)) }
                        if (notes.isEmpty()) item { EmptyState("لا توجد ملاحظات بعد.") }
                        items(notes) { (id, text) ->
                            ListRow("سورة ${repo.surah(id / 1000).name} – ${Arabic.digits(id % 1000)}", text, leading = { Icon(Icons.Filled.Edit, null) }, onClick = { nav.reader(id / 1000, id % 1000) })
                        }
                    }
                }
            }
        }
    }
    if (showGoto) GotoDialog(onDismiss = { showGoto = false }) { s, a -> showGoto = false; nav.reader(s, a) }
}

@Composable
fun GotoDialog(onDismiss: () -> Unit, onGo: (Int, Int) -> Unit) {
    val repo = LocalRepo.current
    var s by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("1") }
    val sn = s.toIntOrNull()?.takeIf { it in 1..114 }
    val an = a.toIntOrNull()
    val valid = sn != null && an != null && an in 1..repo.surah(sn).ayahCount
    AlertDialog(onDismissRequest = onDismiss, title = { Text("الانتقال إلى آية") }, text = {
        Column {
            OutlinedTextField(s, { s = it.filter(Char::isDigit) }, label = { Text("رقم السورة (1–114)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            if (sn != null) Text("سورة ${repo.surah(sn).name} – ${Arabic.digits(repo.surah(sn).ayahCount)} آية", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(a, { a = it.filter(Char::isDigit) }, label = { Text("رقم الآية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        }
    }, confirmButton = { TextButton(enabled = valid, onClick = { onGo(sn!!, an!!) }) { Text("انتقال") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable
fun ReaderScreen(nav: Nav, surahId: Int, startAyah: Int) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val surah = repo.surah(surahId)
    val ayat = remember(surahId) { repo.ayat(surahId) }
    val hasBasmala = surahId != 1 && surahId != 9
    val offset = if (hasBasmala) 2 else 1 // header (+ basmala)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (startAyah - 1).coerceAtLeast(0) + if (startAyah > 1) offset else 0)
    var selected by remember { mutableStateOf<Ayah?>(null) }
    var marks by remember { mutableStateOf(user.bookmarks().map { it.first }.toSet()) }
    val qSize = LocalZadText.current.quranSize
    val showEn = com.zad.muslim.util.L.en || app.prefs.showTranslation
    val en = remember(surahId, showEn) { if (showEn) repo.translation(surahId) else emptyMap() }

    val firstVisible by remember { derivedStateOf { ayat.getOrNull((state.firstVisibleItemIndex - offset).coerceAtLeast(0)) } }
    LaunchedEffect(surahId) {
        snapshotFlow { firstVisible }.distinctUntilChanged().collect { a ->
            if (a != null) {
                app.prefs.lastSurah = a.surah; app.prefs.lastAyah = a.ayah
                withContext(Dispatchers.IO) { user.markPage(a.page) }
            }
        }
    }
    LaunchedEffect(surahId) { user.addHistory("surah", "$surahId", "سورة ${surah.name}") }
    DisposableEffect(Unit) { onDispose { app.refresh() } }

    val fv = firstVisible
    ZadScaffold(tr("سورة ${surah.name}", "Surah ${surah.nameEn}"), nav, actions = {
        if (fv != null) Text("ج${Arabic.digits(fv.juz)} • ح${Arabic.digits(fv.hizb)} • ص${Arabic.digits(fv.page)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(end = 8.dp))
    }) { pad ->
        LazyColumn(state = state, modifier = Modifier.padding(pad), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    OrnamentDivider()
                    Text("سورة ${surah.name}", style = TextStyle(fontFamily = QuranFont, fontSize = (qSize + 4).sp), color = MaterialTheme.colorScheme.primary)
                    Text("${surah.revelation} • آياتها ${Arabic.digits(surah.ayahCount)} • ترتيبها ${Arabic.digits(surah.id)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OrnamentDivider()
                }
            }
            if (hasBasmala) item {
                Text("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ", Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = TextAlign.Center,
                    style = TextStyle(fontFamily = QuranFont, fontSize = qSize.sp), color = MaterialTheme.colorScheme.onBackground)
            }
            items(ayat, key = { it.id }) { a ->
                val marked = a.id in marks
                val bg = if (marked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else androidx.compose.ui.graphics.Color.Transparent
                Column(Modifier.fillMaxWidth().clickable { selected = a }.background(bg).padding(horizontal = 18.dp, vertical = 6.dp)) {
                    val prev = ayat.getOrNull(a.ayah - 2)
                    if (prev != null && prev.rub != a.rub) {
                        val q = (a.rub - 1) % 4
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                            StarOrnament(14.dp); Spacer(Modifier.width(6.dp))
                            Text((listOf("", "ربع ", "نصف ", "ثلاثة أرباع ")[q]) + "الحزب ${Arabic.digits(a.hizb)}" + if (prev.juz != a.juz) " • الجزء ${Arabic.digits(a.juz)}" else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    Text(
                        a.text + "\u00A0" + Arabic.digits(a.ayah),
                        style = TextStyle(fontFamily = QuranFont, fontSize = qSize.sp, lineHeight = (qSize * 2.05f).sp, textAlign = TextAlign.Justify),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    en[a.ayah]?.let { t ->
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                            Text("(${a.ayah}) $t", Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (surahId > 1) OutlinedButton(onClick = { nav.c.popBackStack(); nav.reader(surahId - 1) }) { Text(tr("السورة السابقة", "Previous surah")) } else Spacer(Modifier)
                    if (surahId < 114) Button(onClick = { nav.c.popBackStack(); nav.reader(surahId + 1) }) { Text(tr("السورة التالية", "Next surah")) }
                }
                SourceLine("النص: مصحف المدينة النبوية برواية حفص – مجمع الملك فهد لطباعة المصحف الشريف")
                if (en.isNotEmpty()) SourceLine("English: Saheeh International (Tanzil.net) – translation of the meanings")
            }
        }
    }
    selected?.let { a ->
        AyahSheet(a, onDismiss = { selected = null; marks = user.bookmarks().map { it.first }.toSet() })
    }
}

@Composable
fun AyahSheet(a: Ayah, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val scope = rememberCoroutineScope()
    val surah = repo.surah(a.surah)
    val ref = "سورة ${surah.name}، الآية ${Arabic.digits(a.ayah)}"
    var src by remember { mutableStateOf(app.prefs.tafsirSource) }
    var ikReady by remember { mutableStateOf(ContentDb.ibnKathirReady(ctx)) }
    var ikProgress by remember { mutableStateOf<Float?>(null) }
    var tafsir by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(src, ikReady) { tafsir = withContext(Dispatchers.IO) { repo.tafsir(src, a.surah, a.ayah) } }
    var bookmarked by remember { mutableStateOf(user.isBookmarked(a.id)) }
    var note by remember { mutableStateOf(user.note(a.id) ?: "") }
    var editing by remember { mutableStateOf(false) }
    val qSize = LocalZadText.current.quranSize

    ModalBottomSheet(onDismissRequest = { if (editing) user.setNote(a.id, note); onDismiss() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Text(a.text + "\u00A0" + Arabic.digits(a.ayah), style = TextStyle(fontFamily = QuranFont, fontSize = qSize.sp, lineHeight = (qSize * 2f).sp))
            Text(ref + " • الجزء ${Arabic.digits(a.juz)} • الصفحة ${Arabic.digits(a.page)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            val enText = remember(a.id) { repo.translation(a.surah)[a.ayah] }
            if (enText != null && (com.zad.muslim.util.L.en || app.prefs.showTranslation)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Text(enText, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
                }
                SourceLine("Saheeh International (Tanzil.net)")
            }
            Row {
                IconButton(onClick = { bookmarked = user.toggleBookmark(a.id, ref) }) {
                    Icon(if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, "علامة", tint = if (bookmarked) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FavButton("ayah", "${a.id}", ref)
                IconButton(onClick = { editing = !editing; if (!editing) user.setNote(a.id, note) }) { Icon(Icons.Filled.Edit, "ملاحظة") }
                ShareCopyButtons("﴿${Arabic.quranForExport(a.text)}﴾\n[$ref]")
            }
            if (editing || note.isNotBlank()) {
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("ملاحظتي الشخصية") }, enabled = editing, minLines = 2)
                if (editing) TextButton(onClick = { user.setNote(a.id, note); editing = false }) { Text("حفظ الملاحظة") }
            }
            OrnamentDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("muyassar" to "الميسر", "mukhtasar" to "المختصر", "ibnkathir" to "ابن كثير").forEach { (k, t) ->
                    FilterChip(selected = src == k, onClick = { src = k; app.prefs.tafsirSource = k }, label = { Text(t) })
                }
            }
            Spacer(Modifier.height(8.dp))
            if (src == "ibnkathir" && !ikReady) {
                NoticeCard("تفسير ابن كثير مضمّن في التطبيق بصيغة مضغوطة لتوفير المساحة. يحتاج تفعيله مرة واحدة إلى نحو ٩٠ ميغابايت من مساحة الجهاز، ولا يتطلب إنترنت.")
                Spacer(Modifier.height(8.dp))
                val p = ikProgress
                if (p != null) LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                else Button(onClick = {
                    ikProgress = 0f
                    scope.launch(Dispatchers.IO) {
                        runCatching { ContentDb.installIbnKathir(ctx) { ikProgress = it } }
                        ikReady = ContentDb.ibnKathirReady(ctx); ikProgress = null
                    }
                }) { Text("تفعيل تفسير ابن كثير") }
            } else {
                val t = tafsir
                if (t == null) Text("لا يوجد تفسير لهذه الآية في المصدر المختار.", style = MaterialTheme.typography.bodyMedium)
                else Text(t, style = MaterialTheme.typography.bodyLarge)
                val s = repo.source(src)
                if (s != null) SourceLine("${s.title} – ${s.author}")
                if (t != null) Row { ShareCopyButtons("$ref\n\n$t\n\n[${s?.title ?: ""}]") }
            }
        }
    }
}
