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
fun SearchScreen(nav: Nav) {
    val repo = LocalRepo.current
    var q by remember { mutableStateOf("") }
    val all = linkedMapOf("quran" to "القرآن", "tafsir" to "التفسير", "azkar" to "الأذكار والأدعية", "hadith" to "الأحاديث", "topics" to "العقيدة والفقه")
    val scopes = remember { mutableStateListOf("quran", "azkar", "hadith", "topics") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(q, scopes.toList()) {
        delay(300)
        busy = true
        hits = withContext(Dispatchers.IO) { repo.search(q, scopes.toSet()) }
        busy = false
    }
    ZadScaffold("البحث الشامل", nav) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), placeholder = { Text("اكتب كلمة أو عبارة (يتجاهل التشكيل والهمزات)") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, "مسح") } })
            FlowRow(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                all.forEach { (k, t) -> FilterChip(k in scopes, { if (k in scopes) scopes.remove(k) else scopes.add(k) }, label = { Text(t) }) }
            }
            if (Arabic.normalize(q).length >= 2) TextButton(onClick = { nav.go("lib/search?q=${android.net.Uri.encode(q)}") }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("ابحث عن «$q» في الكتب الستة كاملة ←")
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
    ZadScaffold("المفضلة وسجل القراءة", nav) { pad ->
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
    ZadScaffold("المسبحة", nav) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                phrases.forEachIndexed { i, t -> FilterChip(phrase == i, { phrase = i; count = 0 }, label = { Text(Arabic.stripTashkeel(t)) }) }
            }
            Spacer(Modifier.height(16.dp))
            Text(phrases[phrase], style = TextStyle(fontFamily = QuranFont, fontSize = 30.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Surface(onClick = {
                count++; total++; p.tasbeehTotal = total
                if (p.vibrate && Build.VERSION.SDK_INT >= 26) vib?.vibrate(VibrationEffect.createOneShot(if (target > 0 && count % target == 0) 120 else 12, VibrationEffect.DEFAULT_AMPLITUDE))
            }, shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(220.dp),
                border = androidx.compose.foundation.BorderStroke(4.dp, Gold)) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Arabic.digits(count), style = MaterialTheme.typography.displaySmall.copy(fontSize = 56.sp), color = MaterialTheme.colorScheme.onPrimary)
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
        }
    }
}

// ------------------------------------------------------------------ حاسبة الزكاة
@Composable
fun ZakatScreen(nav: Nav) {
    var cash by remember { mutableStateOf("") }
    var goldG by remember { mutableStateOf("") }
    var silverG by remember { mutableStateOf("") }
    var trade by remember { mutableStateOf("") }
    var receivable by remember { mutableStateOf("") }
    var debts by remember { mutableStateOf("") }
    var goldPrice by remember { mutableStateOf("") }
    var silverPrice by remember { mutableStateOf("") }
    var nisabGoldG by remember { mutableStateOf("85") }
    var nisabSilverG by remember { mutableStateOf("595") }
    var basis by remember { mutableStateOf("gold") }
    fun d(s: String) = s.replace(',', '.').toDoubleOrNull() ?: 0.0
    val gp = d(goldPrice); val sp = d(silverPrice)
    val totalWealth = d(cash) + d(goldG) * gp + d(silverG) * sp + d(trade) + d(receivable) - d(debts)
    val nisab = if (basis == "gold") d(nisabGoldG) * gp else d(nisabSilverG) * sp
    val due = nisab > 0 && totalWealth >= nisab
    val zakat = if (due) totalWealth * 0.025 else 0.0
    ZadScaffold("حاسبة الزكاة", nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            NoticeCard("أدخل الأموال التي حال عليها الحول (سنة هجرية كاملة) وبلغت النصاب، بالعملة نفسها. الحاسبة أداة مساعدة لا تغني عن سؤال أهل العلم في الحالات الخاصة (الديون، الأسهم، المال المستفاد أثناء الحول…).")
            Spacer(Modifier.height(10.dp))
            Text("الأموال", style = MaterialTheme.typography.titleMedium)
            ZField("النقود والأرصدة", cash) { cash = it }
            ZField("الذهب (بالغرام، عيار 24 أو ما يعادله)", goldG) { goldG = it }
            ZField("الفضة (بالغرام)", silverG) { silverG = it }
            ZField("قيمة عروض التجارة (بسعر البيع الحالي)", trade) { trade = it }
            ZField("ديون لك مرجوّة السداد", receivable) { receivable = it }
            ZField("ديون عليك حالّة (تُخصم)", debts) { debts = it }
            OrnamentDivider()
            Text("الأسعار والنصاب", style = MaterialTheme.typography.titleMedium)
            ZField("سعر غرام الذهب اليوم", goldPrice) { goldPrice = it }
            ZField("سعر غرام الفضة اليوم", silverPrice) { silverPrice = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(basis == "gold", { basis = "gold" }); Text("النصاب بالذهب")
                Spacer(Modifier.width(12.dp))
                RadioButton(basis == "silver", { basis = "silver" }); Text("النصاب بالفضة")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nisabGoldG, { nisabGoldG = it }, Modifier.weight(1f), label = { Text("نصاب الذهب (غ)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(nisabSilverG, { nisabSilverG = it }, Modifier.weight(1f), label = { Text("نصاب الفضة (غ)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            Text("القيم الافتراضية (85 غ ذهب، 595 غ فضة) هي التقدير المعاصر الشائع لعشرين مثقالاً ومئتي درهم، وقد تختلف قليلاً بحسب المرجع؛ يمكنك تعديلها.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            HeroCard {
                Text("صافي المال الزكوي: ${Arabic.digits("%,.2f".format(totalWealth))}", color = com.zad.muslim.ui.theme.Ivory, style = MaterialTheme.typography.titleMedium)
                Text("النصاب: ${if (nisab > 0) Arabic.digits("%,.2f".format(nisab)) else "أدخل سعر ${if (basis == "gold") "الذهب" else "الفضة"}"}", color = com.zad.muslim.ui.theme.GoldSoft, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(if (nisab <= 0) "—" else if (due) "الزكاة الواجبة: ${Arabic.digits("%,.2f".format(zakat))}" else "لم يبلغ المال النصاب، فلا زكاة فيه",
                    color = Gold, style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.height(12.dp))
            Text("طريقة الحساب", style = MaterialTheme.typography.titleMedium)
            Text("١) يُجمع النقد وقيمة الذهب والفضة وعروض التجارة والديون المرجوّة، وتُطرح الديون الحالّة.\n٢) يُقارن الناتج بالنصاب (قيمة الذهب أو الفضة المحددة).\n٣) إن بلغ النصاب وحال عليه الحول وجب إخراج ربع العشر (2.5%).",
                style = MaterialTheme.typography.bodyMedium)
            SourceLine("ربع العشر: صحيح البخاري (1454) «وفي الرقة ربع العشر». النصاب: صحيح البخاري (1405) «ليس فيما دون خمس أواق صدقة». مصارف الزكاة: سورة التوبة 60.")
        }
    }
}

@Composable
private fun ZField(label: String, v: String, set: (String) -> Unit) {
    OutlinedTextField(v, set, Modifier.fillMaxWidth().padding(vertical = 3.dp), label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

// ------------------------------------------------------------------ المهام العبادية
@Composable
fun TasksScreen(nav: Nav) {
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    var tasks by remember { mutableStateOf(user.tasks()) }
    var adding by remember { mutableStateOf("") }
    ZadScaffold("المهام العبادية اليومية", nav) { pad ->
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
    ZadScaffold("الإحصائيات", nav) { pad ->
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

private fun Hijri7(d: java.time.LocalDate) = Arabic.digits(d.dayOfMonth) + "/" + Arabic.digits(d.monthValue)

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
