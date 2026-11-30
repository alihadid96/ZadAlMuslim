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
    var books by remember { mutableStateOf<List<com.zad.muslim.data.Book>?>(null) }
    LaunchedEffect(category) { books = withContext(Dispatchers.IO) { repo.books(category) } }
    ZadScaffold(catTitle(category), nav) { pad ->
        val list = books
        if (list == null) Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(vertical = 12.dp)) {
            item {
                NoticeCard(
                    if (category == "seerah") "نصوص كاملة لكتب السيرة منقولة حرفياً عن طبعاتها المحققة (المكتبة الشاملة عبر مشروع OpenITI)، مقسمة على عناوين الكتب الأصلية مع رقم الصفحة. لم يُضف «الرحيق المختوم» ولا «اللؤلؤ المكنون» لعدم توفر نص رقمي كامل موثوق لهما مرخّص للنشر."
                    else "النص منقول حرفياً عن طبعته المحققة مع الإحالة إلى الصفحة.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(list, key = { it.id }) { b ->
                ListRow(b.title, "${b.author}\n${Arabic.digits(b.sections)} ${tr("باباً وفصلاً", "sections")}" + (b.sharhTitle?.let { " • ${tr("مع شرح", "with commentary")}: $it" } ?: ""),
                    leading = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.secondary) },
                    onClick = { nav.go("book/${b.id}") })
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
    LaunchedEffect(bookId) { withContext(Dispatchers.IO) { book = repo.book(bookId); toc = repo.toc(bookId) } }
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
    var tab by rememberSaveable(bookId, idx) { mutableIntStateOf(0) }
    LaunchedEffect(bookId, idx) { withContext(Dispatchers.IO) { book = repo.book(bookId); sec = repo.section(bookId, idx); count = book?.sections ?: 0 } }
    val s = sec
    val b = book
    val listState = rememberLazyListState()
    LaunchedEffect(tab) { listState.scrollToItem(0) }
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
