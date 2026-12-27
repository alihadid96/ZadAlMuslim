@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import com.zad.muslim.ui.AppHooks
import com.zad.muslim.ui.IoDispatcher
import com.zad.muslim.ui.LocalPlatform
import com.zad.muslim.ui.LocalUser
import com.zad.muslim.ui.isLandscapeScreen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.LocalZadText
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.util.Arabic

private fun sectionTitle(s: String) = when (s) {
    "aqeedah" -> com.zad.muslim.util.tr("العقيدة الإسلامية", "Islamic creed")
    "fiqh" -> com.zad.muslim.util.tr("فقه العبادات – ما لا يسع المسلم جهله", "Fiqh of worship")
    else -> com.zad.muslim.util.tr("تعليم المسلم الجديد", "New Muslim guide")
}

@Composable
fun TopicsScreen(nav: Nav, section: String) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val topics = remember { repo.topics(section) }
    ZadScaffold(sectionTitle(section), nav) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    if (section != "newmuslim") NoticeCard("هذا القسم يعرض النصوص الأصلية (آيات وأحاديث وأذكار مخرّجة) لكل باب، وفي بعض الأبواب فتاوى منقولة حرفياً عن أهل العلم بإحالتها.")
                    if (section == "aqeedah") {
                        Spacer(Modifier.height(10.dp))
                        Card(onClick = { nav.go("book/tawhid") }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Book, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("كتاب التوحيد مع شرحه", style = MaterialTheme.typography.titleMedium)
                                    Text("متن شيخ الإسلام محمد بن عبد الوهاب بآياته وأحاديثه ومسائله، مع شرح «القول المفيد» للشيخ ابن عثيمين لكل باب", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
            var lastParent: String? = null
            topics.forEach { t ->
                val parent = t.parent
                if (parent != null && parent != lastParent) {
                    lastParent = parent
                    item(key = "h_$parent") { Text(parent, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)) }
                }
                item(key = t.id) { ListRow(t.title, leading = { StarOrnament(20.dp, MaterialTheme.colorScheme.secondary) }, onClick = { nav.go("topic/${t.id}") }) }
            }
        }
    }
}

@Composable
fun TopicDetailScreen(nav: Nav, id: Int) {
    val repo = LocalRepo.current
    val t = remember { repo.topic(id) }
    val entries = remember { repo.topicItems(id) }
    val q = LocalZadText.current.quranSize
    ZadScaffold(t?.title ?: "", nav, actions = { if (t != null) FavButton("topic", "$id", t.title) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            item { t?.note?.takeIf { t.section != "newmuslim" }?.let { NoticeCard(it); Spacer(Modifier.height(12.dp)) } }
            items(entries, key = { it.id }) {
                Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        Pill(when (it.kind) {
                            "quran" -> "قرآن كريم"
                            "hadith" -> if (it.sourceId in setOf("bukhari", "muslim", "nawawi")) "حديث صحيح" else "حديث – انظر الحكم في الإحالة"
                            "fatwa" -> if (it.text.length > 2500) "رسالة منقولة" else "فتوى منقولة"
                            else -> "ذكر"
                        })
                        Spacer(Modifier.height(8.dp))
                        if (it.kind == "quran") Text(it.text, style = TextStyle(fontFamily = QuranFont, fontSize = q.sp, lineHeight = (q * 2).sp))
                        else Text(it.text, style = MaterialTheme.typography.bodyLarge)
                        SourceLine(it.ref)
                        Row { ShareCopyButtons("${it.text}\n\n[${it.ref}]") }
                    }
                }
            }
        }
    }
}

@Composable
fun AsmaScreen(nav: Nav) {
    val repo = LocalRepo.current
    val list = remember { repo.asma() }
    ZadScaffold(com.zad.muslim.util.tr("أسماء الله الحسنى", "Names of Allah"), nav) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.padding(pad), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { a ->
                Card(onClick = { nav.go("asma/${a.id}") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Arabic.digits(a.id), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(a.name, style = TextStyle(fontFamily = QuranFont, fontSize = 24.sp), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
fun AsmaDetailScreen(nav: Nav, id: Int) {
    val repo = LocalRepo.current
    val a = remember { repo.asma().firstOrNull { it.id == id } }
    val q = LocalZadText.current.quranSize
    ZadScaffold(com.zad.muslim.util.tr("أسماء الله الحسنى", "Names of Allah"), nav, actions = { if (a != null) FavButton("asma", "$id", a.name) }) { pad ->
        if (a == null) return@ZadScaffold
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            HeroCard {
                Text(a.name, style = TextStyle(fontFamily = QuranFont, fontSize = 44.sp), color = com.zad.muslim.ui.theme.Ivory, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                a.translit?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = com.zad.muslim.ui.theme.GoldSoft, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                if (id > 1) OutlinedButton(onClick = { nav.c.popBackStack(); nav.go("asma/${id - 1}") }) { Text("السابق") }
                Spacer(Modifier.weight(1f))
                if (id < 99) OutlinedButton(onClick = { nav.c.popBackStack(); nav.go("asma/${id + 1}") }) { Text("التالي") }
            }
            Spacer(Modifier.height(8.dp))
            Text("الدليل من القرآن الكريم وبيان معناه", style = MaterialTheme.typography.titleMedium)
            if (a.refs.isEmpty()) NoticeCard("لم يُحدَّد موضع قرآني لهذا الاسم في المصدر المعتمد.")
            a.refs.forEach { r ->
                val ayah = remember(r) { repo.ayahRange(r.surah, r.ayah, r.ayah).firstOrNull() }
                val taf = remember(r) { repo.tafsir("muyassar", r.surah, r.ayah) }
                if (ayah != null) Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp)) {
                        if (!r.exact) Pill("ورد المعنى أو الفعل في الآية، لا الاسم بلفظه")
                        Text("﴿${ayah.text}﴾", style = TextStyle(fontFamily = QuranFont, fontSize = q.sp, lineHeight = (q * 2).sp))
                        SourceLine("سورة ${repo.surah(r.surah).name}، الآية ${Arabic.digits(r.ayah)}")
                        if (taf != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(taf, style = MaterialTheme.typography.bodyMedium)
                            SourceLine("التفسير الميسر")
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            NoticeCard(repo.source("asma")?.notes ?: "")
        }
    }
}

/** «سجود السهو وصلاة المسافر»: أبواب الفقه الأكثر سؤالاً، مجمّعة في صفحة واحدة. */
@Composable
fun SahwSafarScreen(nav: Nav) {
    val repo = LocalRepo.current
    val list = remember { repo.topicsByTitle(listOf("سجود السهو", "قصر الصلاة في السفر", "الجمع بين الصلاتين", "مسافة القصر ومدة الإقامة")) }
    ZadScaffold(com.zad.muslim.util.tr("سجود السهو وصلاة المسافر", "Sahw prostration & travel prayer"), nav) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            item { NoticeCard("نصوص منقولة بحروفها: «رسالة في سجود السهو» للشيخ ابن عثيمين، وجوابه الجامع عن صلاة المسافر وصومه، مع الآيات والأحاديث والفتاوى في كل باب."); Spacer(Modifier.height(12.dp)) }
            items(list, key = { it.id }) { t ->
                Card(onClick = { nav.go("topic/${t.id}") }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(t.title, Modifier.padding(18.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
