@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.zad.muslim.data.BooksRepo
import com.zad.muslim.data.Prefs
import androidx.compose.runtime.snapshotFlow
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Ivory
import com.zad.muslim.ui.theme.GoldSoft
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun catTitle(cat: String) = when (cat) {
    "seerah" -> tr("السيرة النبوية", "Prophetic Biography (Seerah)")
    "aqeedah" -> tr("كتب العقيدة", "Aqeedah books")
    else -> tr("الكتب", "Books")
}

@Composable
private fun rememberBooks(): BooksRepo {
    val ctx = LocalContext.current
    return remember { BooksRepo(ctx.applicationContext) }
}

@Composable
fun BooksScreen(nav: Nav, category: String) {
    val repo = rememberBooks()
    val ctx = LocalContext.current
    var books by remember { mutableStateOf<List<com.zad.muslim.data.Book>?>(null) }
    var lastTitles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(category) {
        withContext(Dispatchers.IO) {
            val list = repo.books(category)
            val marks = Prefs(ctx).bookMarks()
            lastTitles = list.mapNotNull { b -> marks[b.id]?.let { m -> repo.toc(b.id).firstOrNull { it.first == m.idx }?.let { b.id to it.second } } }.toMap()
            books = list
        }
    }
    ZadScaffold(catTitle(category), nav) { pad ->
        val list = books
        if (list == null) Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(vertical = 12.dp)) {
            item {
                NoticeCard(
                    if (category == "seerah") "نصوص كاملة لكتب السيرة منقولة حرفياً عن طبعاتها المحققة، مقسمة على عناوين الكتب الأصلية مع رقم الصفحة."
                    else "النص منقول حرفياً عن طبعته المحققة مع الإحالة إلى الصفحة.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(list, key = { it.id }) { b ->
                ListRow(b.title, "${b.author}\n${Arabic.digits(b.sections)} ${tr("باباً وفصلاً", "sections")}" + (b.sharhTitle?.let { " • ${tr("مع شرح", "with commentary")}: $it" } ?: "") +
                    (lastTitles[b.id]?.let { "\n${tr("آخر قراءة", "Last read")}: $it" } ?: ""),
                    leading = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.secondary) },
                    onClick = { nav.go("book/${b.id}") }, subtitleLines = if (lastTitles[b.id] != null) 4 else 2)
            }
        }
    }
}

@Composable
fun BookTocScreen(nav: Nav, bookId: String) {
    val repo = rememberBooks()
    var book by remember { mutableStateOf<com.zad.muslim.data.Book?>(null) }
    var toc by remember { mutableStateOf<List<Triple<Int, String, Boolean>>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Pair<Int, String>>?>(null) }
    val ctx = LocalContext.current
    // تُقرأ عند كل عودة إلى الفهرس حتى تظهر آخر قراءة مباشرة
    val mark = remember(bookId) { Prefs(ctx).bookMark(bookId) }
    // الكتاب وفهرسه يظهران معاً، حتى لا تبقى القائمة مُمرَّرة تحت بطاقة الكتاب إن وصل الفهرس قبلها
    LaunchedEffect(bookId) { val (b, t) = withContext(Dispatchers.IO) { repo.book(bookId) to repo.toc(bookId) }; book = b; toc = t }
    LaunchedEffect(query) { hits = if (query.trim().length < 2) null else withContext(Dispatchers.IO) { repo.search(bookId, query) } }
    val b = book
    ZadScaffold(b?.title ?: "", nav, actions = { if (b != null) FavButton("book", bookId, b.title) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (b != null) item {
                HeroCard(Modifier.padding(16.dp)) {
                    Text(b.title, style = MaterialTheme.typography.titleLarge, color = Ivory)
                    Text(b.author, style = MaterialTheme.typography.bodyMedium, color = GoldSoft)
                    Spacer(Modifier.height(6.dp))
                    Text(b.edition, style = MaterialTheme.typography.bodySmall, color = Ivory.copy(alpha = .85f))
                    if (b.sharhTitle != null) {
                        Spacer(Modifier.height(6.dp))
                        Text("${tr("الشرح", "Commentary")}: ${b.sharhTitle} – ${b.sharhAuthor}", style = MaterialTheme.typography.bodySmall, color = GoldSoft)
                    }
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
                    placeholder = { Text(tr("ابحث في هذا الكتاب", "Search this book")) }, leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.height(8.dp))
                val lastTitle = mark?.let { m -> toc.firstOrNull { it.first == m.idx }?.second }
                if (mark != null && lastTitle != null && hits == null) {
                    Card(onClick = { nav.go("book/$bookId/${mark.idx}") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Bookmark, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr("تابع القراءة", "Continue reading"), style = MaterialTheme.typography.titleMedium)
                                Text(lastTitle + (if (mark.tab == 1) " • ${tr("الشرح", "Commentary")}" else ""), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            val h = hits
            if (h != null) {
                if (h.isEmpty()) item { EmptyState(tr("لا نتائج", "No results")) }
                items(h, key = { "h${it.first}" }) { (idx, t) -> ListRow(t, leading = { NumberBadge(Arabic.digits(idx)) }, onClick = { nav.go("book/$bookId/$idx?q=${android.net.Uri.encode(query.trim())}") }) }
            } else items(toc, key = { it.first }) { (idx, t, hasText) ->
                if (!hasText) Text(t, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp))
                // في كتاب التوحيد يطابق الرقمُ رقمَ الباب (القسم الأول هو الترجمة «كتاب التوحيد»)
                else ListRow(t, leading = { if (bookId == "tawhid" && idx == 1) StarOrnament(30.dp) else NumberBadge(Arabic.digits(if (bookId == "tawhid") idx - 1 else idx)) },
                    trailing = if (mark?.idx == idx) ({ Icon(Icons.Filled.Bookmark, tr("آخر قراءة", "Last read"), tint = MaterialTheme.colorScheme.secondary) }) else null,
                    onClick = { nav.go("book/$bookId/$idx") })
            }
        }
    }
}

/** فقرة من النص مع تمييز الآيات {…} والعناوين الفرعية 【…】 وكلمة البحث. */
@Composable
private fun Paragraph(p: String, highlight: String?) {
    val primary = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.secondaryContainer
    if (p.startsWith("【") && p.endsWith("】")) {
        Text(p.trim('【', '】'), style = MaterialTheme.typography.titleMedium, color = primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        return
    }
    val ann = remember(p, highlight, primary, mark) {
        buildAnnotatedString {
            var i = 0
            while (i < p.length) {
                val o = p.indexOf('{', i)
                val c = if (o < 0) -1 else p.indexOf('}', o)
                if (o < 0 || c < 0) { append(p.substring(i)); break }
                append(p.substring(i, o))
                withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) { append("﴿" + p.substring(o + 1, c) + "﴾") }
                i = c + 1
            }
            val nq = highlight?.trim()?.takeIf { it.length >= 2 }
            if (nq != null) {
                val plain = toAnnotatedString().text
                var k = plain.indexOf(nq)
                while (k >= 0) { addStyle(SpanStyle(background = mark), k, k + nq.length); k = plain.indexOf(nq, k + nq.length) }
            }
        }
    }
    Text(ann, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 5.dp))
}

@Composable
fun BookSectionScreen(nav: Nav, bookId: String, idx: Int, highlight: String?) {
    val repo = rememberBooks()
    var book by remember { mutableStateOf<com.zad.muslim.data.Book?>(null) }
    var sec by remember { mutableStateOf<com.zad.muslim.data.BookSection?>(null) }
    var count by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    // علامة القراءة: إن كان هذا آخر قسم قُرئ نعود إلى التبويب والموضع نفسيهما
    val saved = remember(bookId, idx) { prefs.bookMark(bookId)?.takeIf { it.idx == idx } }
    var tab by rememberSaveable(bookId, idx) { mutableIntStateOf(saved?.tab ?: 0) }
    var restored by remember(bookId, idx) { mutableStateOf(false) }
    LaunchedEffect(bookId, idx) { withContext(Dispatchers.IO) { book = repo.book(bookId); sec = repo.section(bookId, idx); count = book?.sections ?: 0 } }
    val s = sec
    val b = book
    val listState = rememberLazyListState()
    LaunchedEffect(tab) { if (restored) listState.scrollToItem(0) }
    LaunchedEffect(s) {
        if (s == null || restored) return@LaunchedEffect
        if (s.sharh == null && tab == 1) tab = 0
        saved?.item?.takeIf { it > 0 && saved.tab == tab }?.let { runCatching { listState.scrollToItem(it) } }
        restored = true
    }
    LaunchedEffect(s, tab, restored) {
        if (s == null || !restored) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }.collect { prefs.setBookMark(bookId, com.zad.muslim.data.ZadPrefs.BookMark(idx, tab, it)) }
    }
    ZadScaffold(s?.title ?: "", nav, actions = {
        if (s != null) ShareCopyButtons("${s.title}\n\n${(if (tab == 1) s.sharh else s.text)?.take(3000)}\n\n[${if (tab == 1) b?.sharhTitle else b?.title}${(if (tab == 1) s.sharhPage else s.page)?.let { "، $it" } ?: ""}]")
    }) { pad ->
        if (s == null || b == null) { Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@ZadScaffold }
        Column(Modifier.padding(pad)) {
            if (s.sharh != null) TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text(tr("المتن", "Text")) })
                Tab(tab == 1, { tab = 1 }, text = { Text("${tr("الشرح", "Commentary")}: ${b.sharhTitle}") })
            }
            LazyColumn(state = listState, contentPadding = PaddingValues(16.dp)) {
                val body = if (tab == 0) s.text else (s.sharh ?: "")
                val paras = body.split('\n').filter { it.isNotBlank() }
                if (paras.isEmpty()) item { NoticeCard(tr("هذا عنوان جامع، وتفاصيله في الأقسام التالية.", "This is a heading; its content follows in the next sections.")) }
                items(paras.size) { i -> Paragraph(paras[i], highlight) }
                item {
                    Spacer(Modifier.height(8.dp))
                    if (tab == 0) SourceLine("${b.title} – ${b.author}${s.page?.let { "، $it" } ?: ""}. ${b.edition}")
                    else SourceLine("${b.sharhTitle} – ${b.sharhAuthor}${s.sharhPage?.let { "، $it" } ?: ""}. ${b.sharhEdition}")
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (idx > 1) OutlinedButton(onClick = { nav.c.popBackStack(); nav.go("book/$bookId/${idx - 1}") }) { Text(tr("السابق", "Previous")) } else Spacer(Modifier)
                        if (idx < count) Button(onClick = { nav.c.popBackStack(); nav.go("book/$bookId/${idx + 1}") }) { Text(tr("التالي", "Next")) }
                    }
                }
            }
        }
    }
}
