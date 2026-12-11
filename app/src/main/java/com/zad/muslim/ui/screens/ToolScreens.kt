@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.data.SearchHit
import com.zad.muslim.data.UserDb
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.util.Arabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ البحث
@Composable
fun SearchScreen(nav: Nav, initialQuery: String = "") {
    val repo = LocalRepo.current
    var q by rememberSaveable { mutableStateOf(initialQuery) }
    val all = linkedMapOf("quran" to "القرآن", "tafsir" to "التفسير", "azkar" to "الأذكار والأدعية", "hadith" to "الأحاديث", "topics" to "العقيدة والفقه")
    val scopes = remember { mutableStateListOf("quran", "azkar", "hadith", "topics") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val libReady = remember { com.zad.muslim.data.HadithLibDb.ready(ctx) }
    LaunchedEffect(q, scopes.toList()) {
        delay(300)
        busy = true
        hits = withContext(Dispatchers.IO) {
            val local = repo.search(q, scopes.toSet())
            // الكتب الستة كاملة: تُضاف نتائجها هنا إذا كانت المكتبة مفتوحة من قبل (لا نفك ٧٠ م.ب من شاشة البحث)
            val lib = if ("hadith" in scopes && libReady && Arabic.normalize(q).length >= 2) runCatching {
                com.zad.muslim.data.HadithLib(ctx).search(com.zad.muslim.data.LibQuery(text = q), limit = 60).map { h ->
                    SearchHit("lib", h.uid, "${com.zad.muslim.data.HadithLib.NAMES[h.collection] ?: h.collection} – ${Arabic.digits(h.number)}", Arabic.snippetAround(h.text ?: "", q))
                }
            }.getOrDefault(emptyList()) else emptyList()
            local + lib
        }
        busy = false
    }
    ZadScaffold(com.zad.muslim.util.tr("البحث الشامل", "Search"), nav) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), placeholder = { Text("كلمات، أو (جملة بين أقواس) للبحث عنها متصلة") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, "مسح") } })
            FlowRow(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                all.forEach { (k, t) -> FilterChip(k in scopes, { if (k in scopes) scopes.remove(k) else scopes.add(k) }, label = { Text(t) }) }
            }
            if (q.isEmpty()) Text("يتجاهل البحث التشكيل والهمزات. اكتب الجملة بين أقواس أو علامتي تنصيص، مثل: (يا أيها الذين آمنوا)، لتظهر النتائج التي فيها الجملة نفسها متصلة.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            if (Arabic.normalize(q).length >= 2) {
                if (Arabic.isPhraseQuery(q)) Box(Modifier.padding(horizontal = 16.dp)) { Pill("بحث عن الجملة متصلة") }
                if (!libReady) TextButton(onClick = { nav.go("lib/search?q=${android.net.Uri.encode(q)}") }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("ابحث عن «$q» في الكتب الستة كاملة ←")
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (Arabic.normalize(q).length >= 2 && !busy) Text("${Arabic.digits(hits.size)} نتيجة", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(hits) { h ->
                    ListRow(h.title, h.snippet, onClick = {
                        when (h.kind) {
                            "ayah" -> h.id.toInt().let { nav.reader(it / 1000, it % 1000) }
                            "tafsir" -> h.id.toInt().let { nav.reader(it / 1000, it % 1000) }
                            "zikr" -> nav.go("zikr/${h.id}")
                            "hadith" -> nav.go("hadith/${h.id}")
                            "topic" -> nav.go("topic/${h.id}")
                            "lib" -> nav.go("lib/uid/${android.net.Uri.encode(h.id)}")
                        }
                    })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ المفضلة
@Composable
fun FavoritesScreen(nav: Nav) {
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val favs = remember { user.favorites() }
    val history = remember { user.history() }
    var tab by remember { mutableIntStateOf(0) }
    ZadScaffold(com.zad.muslim.util.tr("المفضلة وسجل القراءة", "Favorites & history"), nav) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(tab == 0, { tab = 0 }, text = { Text("المفضلة") }); Tab(tab == 1, { tab = 1 }, text = { Text("آخر ما قرأت") })
            }
            val list = if (tab == 0) favs else history
            LazyColumn {
                if (list.isEmpty()) item { EmptyState(if (tab == 0) "اضغط على أيقونة القلب في أي آية أو حديث أو ذكر لإضافته هنا." else "لا يوجد سجل بعد.") }
                items(list) { f ->
                    val label = when (f.kind) { "ayah" -> "آية"; "hadith", "lib" -> "حديث"; "zikr" -> "ذكر"; "asma" -> "اسم"; "topic" -> "باب"; "surah" -> "سورة"; else -> "" }
                    ListRow(f.title, label, leading = { Pill(label) }, onClick = {
                        when (f.kind) {
                            "ayah" -> f.id.toInt().let { nav.reader(it / 1000, it % 1000) }
                            "surah" -> nav.reader(f.id.toInt())
                            "hadith" -> nav.go("hadith/${f.id}")
                            "zikr" -> nav.go("zikr/${f.id}")
                            "asma" -> nav.go("asma/${f.id}")
                            "topic" -> nav.go("topic/${f.id}")
                            "lib" -> nav.go("lib/uid/${android.net.Uri.encode(f.id)}")
                        }
                    })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ المسبحة
@Composable
fun TasbeehScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = LocalApp.current.prefs
    val phrases = listOf("سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لَا إِلَهَ إِلَّا اللَّهُ", "أَسْتَغْفِرُ اللَّهَ", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ")
    var phrase by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(p.tasbeehTarget) }
    var total by remember { mutableLongStateOf(p.tasbeehTotal) }
    val vib = remember { ctx.getSystemService(Vibrator::class.java) }
    ZadScaffold(com.zad.muslim.util.tr("المسبحة", "Tasbeeh"), nav) { pad ->
        // الشاشة تتسع لكل الأحجام: الدائرة تصغر على الشاشات القصيرة أو مع خط النظام الكبير، والمحتوى يُمرَّر عند الحاجة
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
        val circle = minOf(220.dp, maxWidth * 0.62f, maxHeight * 0.30f).coerceAtLeast(140.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                phrases.forEachIndexed { i, t -> FilterChip(phrase == i, { phrase = i; count = 0 }, label = { Text(Arabic.stripTashkeel(t)) }) }
            }
            Spacer(Modifier.height(16.dp))
            Text(phrases[phrase], style = TextStyle(fontFamily = QuranFont, fontSize = 30.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Surface(onClick = {
                count++; total++; p.tasbeehTotal = total
                if (p.vibrate && Build.VERSION.SDK_INT >= 26) vib?.vibrate(VibrationEffect.createOneShot(if (target > 0 && count % target == 0) 120 else 12, VibrationEffect.DEFAULT_AMPLITUDE))
            }, shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(circle),
                border = androidx.compose.foundation.BorderStroke(4.dp, Gold)) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Arabic.digits(count), style = MaterialTheme.typography.displaySmall.copy(fontSize = (56 * circle.value / 220).sp), color = MaterialTheme.colorScheme.onPrimary)
                        if (target > 0) Text("الدورة ${Arabic.digits(count / target + 1)} • ${Arabic.digits(count % target)}/${Arabic.digits(target)}", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(33, 99, 100, 0).forEach { t -> FilterChip(target == t, { target = t; p.tasbeehTarget = t }, label = { Text(if (t == 0) "بلا حد" else Arabic.digits(t)) }) }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { count = 0 }) { Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(4.dp)); Text("تصفير العداد") }
            Text("المجموع الكلي: ${Arabic.digits(total)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

// ------------------------------------------------------------------ المهام العبادية
@Composable
fun TasksScreen(nav: Nav) {
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    var tasks by remember { mutableStateOf(user.tasks()) }
    var adding by remember { mutableStateOf("") }
    ZadScaffold(com.zad.muslim.util.tr("المهام العبادية اليومية", "Daily worship tasks"), nav) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                val done = tasks.count { it.done }
                Column(Modifier.padding(16.dp)) {
                    Text("أنجزت ${Arabic.digits(done)} من ${Arabic.digits(tasks.size)} اليوم", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size }, Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp))
                    Text("قائمة اختيارية خاصة بك، تُعاد يومياً تلقائياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(tasks, key = { it.id }) { t ->
                ListRow(t.title, leading = {
                    Checkbox(t.done, { user.toggleTask(t.id); tasks = user.tasks() })
                }, trailing = {
                    IconButton(onClick = { user.removeTask(t.id); tasks = user.tasks() }) { Icon(Icons.Filled.Delete, "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }, onClick = { user.toggleTask(t.id); tasks = user.tasks() })
            }
            item {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(adding, { adding = it }, Modifier.weight(1f), placeholder = { Text("أضف مهمة…") }, singleLine = true)
                    IconButton(enabled = adding.isNotBlank(), onClick = { user.addTask(adding.trim()); adding = ""; tasks = user.tasks() }) { Icon(Icons.Filled.Add, "إضافة") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ الإحصائيات
@Composable
fun StatsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val repo = LocalRepo.current
    val az = remember { user.azkarHistory(7) }
    val pages = remember { user.pagesHistory(7) }
    val groupsTotal = remember { repo.zikrGroups().size }
    ZadScaffold(com.zad.muslim.util.tr("الإحصائيات", "Statistics"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("أقسام الأذكار المكتملة (آخر ٧ أيام)", style = MaterialTheme.typography.titleMedium)
            Bars(az.map { Hijri7(it.first) to it.second }, max = az.maxOf { it.second }.coerceAtLeast(4))
            Spacer(Modifier.height(16.dp))
            Text("صفحات القرآن المقروءة (آخر ٧ أيام)", style = MaterialTheme.typography.titleMedium)
            Bars(pages.map { Hijri7(it.first) to it.second }, max = pages.maxOf { it.second }.coerceAtLeast(LocalApp.current.prefs.dailyPagesGoal))
            Spacer(Modifier.height(16.dp))
            ListRow("مجموع التسبيح", Arabic.digits(LocalApp.current.prefs.tasbeehTotal))
            ListRow("عدد أقسام الأذكار", Arabic.digits(groupsTotal))
        }
    }
}

private fun Hijri7(d: java.time.LocalDate) = (d.dayOfMonth).toString() + "/" + (d.monthValue).toString()

@Composable
private fun Bars(data: List<Pair<String, Int>>, max: Int) {
    Row(Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        data.forEach { (label, v) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(Arabic.digits(v), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.padding(horizontal = 6.dp).fillMaxWidth().height((110 * v / max.coerceAtLeast(1)).coerceAtLeast(2).dp)) {
                    Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp), color = MaterialTheme.colorScheme.primary) {}
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
