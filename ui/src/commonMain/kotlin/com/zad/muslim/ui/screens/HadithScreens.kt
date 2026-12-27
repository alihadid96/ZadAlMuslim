@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import com.zad.muslim.ui.AppHooks
import com.zad.muslim.ui.IoDispatcher
import com.zad.muslim.ui.LocalPlatform
import com.zad.muslim.ui.LocalUser
import com.zad.muslim.ui.isLandscapeScreen

import com.zad.muslim.util.urlEncode
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zad.muslim.data.Hadith
import com.zad.muslim.ui.*
import com.zad.muslim.util.Arabic

@Composable
fun HadithHomeScreen(nav: Nav) {
    val repo = LocalRepo.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    ZadScaffold(com.zad.muslim.util.tr("الأحاديث النبوية", "Hadith"), nav, showBack = false, actions = { IconButton(onClick = { nav.go("lib/search") }) { Icon(Icons.Filled.Search, "بحث") } }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text("الكتب الستة") })
                Tab(tab == 1, { tab = 1 }, text = { Text("الأربعون") })
                Tab(tab == 2, { tab = 2 }, text = { Text("مختارات") })
            }
            if (tab == 0) {
                AppHooks.libraryHome(nav)
            } else if (tab == 1) {
                val list = remember { repo.hadiths("nawawi") }
                HadithList(nav, list)
            } else {
                val topics = remember { repo.hadithTopics() }
                LazyColumn {
                    item { NoticeCard("٢٥٠ حديثاً مختاراً من صحيح البخاري وصحيح مسلم حصراً، بالنص الكامل مع الإسناد ورقم الحديث. ويُذكر عند كل حديث إن ورد بلفظه في الصحيح الآخر.", Modifier.padding(16.dp)) }
                    items(topics) { (t, n) ->
                        ListRow(t, "${Arabic.digits(n)} حديثاً", leading = { com.zad.muslim.ui.StarOrnament(22.dp, MaterialTheme.colorScheme.secondary) },
                            onClick = { nav.go("hadith/list/sahihain?topic=${urlEncode(t)}") })
                    }
                }
            }
        }
    }
}

@Composable
fun HadithListScreen(nav: Nav, coll: String, topic: String?) {
    val repo = LocalRepo.current
    val list = remember { repo.hadiths(coll, topic) }
    ZadScaffold(topic ?: "الأحاديث", nav) { pad -> Box(Modifier.padding(pad)) { HadithList(nav, list) } }
}

@Composable
private fun HadithList(nav: Nav, list: List<Hadith>) {
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(list, key = { it.id }) { h ->
            val title = if (h.collection == "nawawi") "الحديث ${Arabic.digits(h.number)}" else (if (h.sourceId == "bukhari") "البخاري " else "مسلم ") + Arabic.digits(h.number)
            ListRow(title, Arabic.stripTashkeel(h.matn ?: h.text).replace("\"", "").trim().take(140),
                leading = { NumberBadge(Arabic.digits(if (h.collection == "nawawi") h.number else "${list.indexOf(h) + 1}")) },
                onClick = { nav.go("hadith/${h.id}") })
        }
    }
}

@Composable
fun HadithDetailScreen(nav: Nav, id: Int) {
    val repo = LocalRepo.current
    val user = LocalUser.current
    val h = remember { repo.hadith(id) }
    var full by rememberSaveable { mutableStateOf(h?.matn == null) }
    LaunchedEffect(id) { if (h != null) user.addHistory("hadith", "$id", h.sourceLabel) }
    ZadScaffold(if (h?.collection == "nawawi") "الأربعون النووية" else "حديث شريف", nav, actions = {
        if (h != null) FavButton("hadith", "$id", h.sourceLabel)
    }) { pad ->
        if (h == null) { EmptyState("غير موجود"); return@ZadScaffold }
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            h.topic?.let { Pill(it) }
            Spacer(Modifier.height(10.dp))
            val narrator = h.narrator
            if (narrator != null && h.collection != "nawawi") {
                Text("عن $narrator رضي الله عنه" + if (narrator.startsWith("عائشة") || narrator.startsWith("أم ") || narrator.startsWith("أسماء") || narrator.startsWith("ميمونة") || narrator.startsWith("حفصة")) "ا" else "",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(6.dp))
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(if (full) h.text else h.matn!!, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
            if (h.matn != null) TextButton(onClick = { full = !full }) { Text(if (full) "عرض المتن فقط" else "عرض النص كاملاً بالإسناد") }
            Spacer(Modifier.height(8.dp))
            SourceLine(h.sourceLabel + (h.bookName?.let { "\n$it" } ?: ""))
            h.alsoIn?.let { SourceLine("وورد بلفظ قريب في: $it (مطابقة آلية للعبارة)") }
            if (h.grade != null) SourceLine("الدرجة: ${h.grade} (من أحاديث الصحيحين)")
            if (h.narrator != null && h.collection != "nawawi") SourceLine("اسم الراوي الأعلى مستخرج آلياً من الإسناد")
            Spacer(Modifier.height(12.dp))
            Text("الشرح والفوائد", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            val sharh = h.sharh
            if (sharh != null) Text(sharh, style = MaterialTheme.typography.bodyLarge)
            else NoticeCard("لم يُدرج شرح لهذا الحديث بعد؛ لأن التطبيق لا يعرض إلا شروحاً منقولة من مصدر موثق ومراجَع، ولم يتوفر بعد شرح بصيغة رقمية مرخّصة. سيُضاف عبر تحديث المحتوى.")
            Spacer(Modifier.height(12.dp))
            Row {
                ShareCardButton { ShareCard("حديث", h.matn ?: h.text, h.sourceLabel, quran = false, plain = "${h.matn ?: h.text}\n\n[${h.sourceLabel}]",
                    grade = h.grade?.takeIf { it.isNotBlank() }?.let { "الحكم: $it" } ?: if (h.collection in setOf("bukhari", "muslim")) "الحكم: صحيح" else null) }
            }
        }
    }
}
