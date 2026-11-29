@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zad.muslim.data.UserDb
import com.zad.muslim.prayer.Prayer
import com.zad.muslim.prayer.PrayerRepo
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.GoldSoft
import com.zad.muslim.ui.theme.Ivory
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

fun fmtTime(t: ZonedDateTime): String = Arabic.digits(t.format(DateTimeFormatter.ofPattern("HH:mm")))
fun fmtDuration(d: Duration): String {
    val s = d.seconds.coerceAtLeast(0)
    return Arabic.digits("%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60))
}

@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val repo = LocalRepo.current
    val prefs = app.prefs
    val user = remember { UserDb.get(ctx) }
    val today = LocalDate.now()
    val hijri = remember(app.tick) { Hijri.of(today, prefs.hijriAdjust) }
    val hasLoc = remember(app.tick) { PrayerRepo.hasLocation(ctx) }
    var now by remember { mutableStateOf(ZonedDateTime.now(PrayerRepo.zone(prefs))) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(PrayerRepo.zone(prefs)); delay(1000) } }
    val next = remember(app.tick, now.minute) { if (hasLoc) PrayerRepo.next(ctx) else null }
    val zikr = remember { repo.dailyZikr(today.dayOfYear) }
    val pagesToday = remember(app.tick) { user.pagesRead() }
    val groupsDone = remember(app.tick) { user.groupsDone() }

    ZadScaffold("زاد المسلم", nav, showBack = false, actions = {
        IconButton(onClick = { nav.go("search") }) { Icon(Icons.Filled.Search, "بحث") }
        IconButton(onClick = { nav.go("settings") }) { Icon(Icons.Filled.Settings, "الإعدادات") }
    }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(hijri.format(), style = MaterialTheme.typography.titleLarge, color = Ivory)
                        Text(Hijri.gregFormat(today), style = MaterialTheme.typography.bodySmall, color = GoldSoft)
                        Hijri.events(hijri).takeIf { it.isNotEmpty() }?.let {
                            Spacer(Modifier.height(4.dp)); Text(it.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = Gold)
                        }
                    }
                    StarOrnament(34.dp)
                }
                Spacer(Modifier.height(16.dp))
                if (next != null) {
                    Text("الصلاة القادمة", style = MaterialTheme.typography.labelMedium, color = GoldSoft)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(next.first.ar, style = MaterialTheme.typography.displaySmall, color = Ivory)
                        Spacer(Modifier.width(12.dp))
                        Text(fmtTime(next.second), style = MaterialTheme.typography.headlineSmall, color = Gold)
                    }
                    Text("بعد ${fmtDuration(Duration.between(now, next.second))} • ${prefs.locName}", style = MaterialTheme.typography.bodyMedium, color = Ivory.copy(alpha = 0.85f))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { nav.go("prayer") }) { Icon(Icons.Filled.Schedule, null); Spacer(Modifier.width(6.dp)); Text("المواقيت") }
                        FilledTonalButton(onClick = { nav.go("qibla") }) { Icon(Icons.Filled.Explore, null); Spacer(Modifier.width(6.dp)); Text("القبلة") }
                    }
                } else {
                    Text("حدّد موقعك لعرض مواقيت الصلاة واتجاه القبلة دون إنترنت", style = MaterialTheme.typography.bodyMedium, color = Ivory)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { nav.go("location") }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                        Icon(Icons.Filled.MyLocation, null); Spacer(Modifier.width(6.dp)); Text("تحديد الموقع")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val tiles = listOf(
                Triple("القرآن الكريم", Icons.Filled.AutoStories, "quran"),
                Triple("الأذكار", Icons.Filled.Spa, "azkar"),
                Triple("الكتب الستة", Icons.AutoMirrored.Filled.MenuBook, "lib"),
                Triple("فقه العبادات", Icons.Filled.LocalLibrary, "topics/fiqh"),
                Triple("العقيدة", Icons.Filled.Lightbulb, "topics/aqeedah"),
                Triple("أسماء الله الحسنى", Icons.Filled.Star, "asma"),
            )
            tiles.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { (t, ic, r) -> SectionTile(t, ic, Modifier.weight(1f)) { nav.go(r) } }
                }
            }

            // الورد القرآني
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الورد القرآني اليوم", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("${Arabic.digits(pagesToday)} / ${Arabic.digits(prefs.dailyPagesGoal)} صفحات", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { (pagesToday.toFloat() / prefs.dailyPagesGoal.coerceAtLeast(1)).coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    val s = repo.surah(prefs.lastSurah)
                    OutlinedButton(onClick = { nav.reader(prefs.lastSurah, prefs.lastAyah) }, modifier = Modifier.fillMaxWidth()) {
                        Text("متابعة القراءة: سورة ${s.name} – الآية ${Arabic.digits(prefs.lastAyah)}")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // الأذكار اليومية
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("متابعة الأذكار اليومية", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "الصباح", 2 to "المساء", 3 to "النوم", 8 to "بعد الصلاة").forEach { (id, t) ->
                            FilterChip(selected = id in groupsDone, onClick = { nav.go("azkar/$id") }, label = { Text(t) },
                                leadingIcon = { Icon(if (id in groupsDone) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, Modifier.size(16.dp)) })
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (zikr != null) Card(onClick = { nav.go("zikr/${zikr.id}") }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { StarOrnament(16.dp); Spacer(Modifier.width(6.dp)); Text("ذكر اليوم", style = MaterialTheme.typography.titleSmall) }
                    Spacer(Modifier.height(8.dp))
                    Text(zikr.text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Start)
                    SourceLine(zikr.reference.take(140))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun MoreScreen(nav: Nav) {
    val items = listOf(
        Triple("مواقيت الصلاة", Icons.Filled.Schedule, "prayer"),
        Triple("اتجاه القبلة", Icons.Filled.Explore, "qibla"),
        Triple("التقويم الهجري", Icons.Filled.DateRange, "calendar"),
        Triple("فقه العبادات", Icons.Filled.LocalLibrary, "topics/fiqh"),
        Triple("العقيدة الإسلامية", Icons.Filled.Lightbulb, "topics/aqeedah"),
        Triple("تعليم المسلم الجديد", Icons.Filled.School, "topics/newmuslim"),
        Triple("أسماء الله الحسنى", Icons.Filled.Star, "asma"),
        Triple("المكتبة الحديثية", Icons.Filled.LocalLibrary, "lib"),
        Triple("المسبحة", Icons.Filled.TouchApp, "tasbeeh"),
        Triple("حاسبة الزكاة", Icons.Filled.Calculate, "zakat"),
        Triple("المهام العبادية", Icons.Filled.CheckBox, "tasks"),
        Triple("الإحصائيات", Icons.Filled.BarChart, "stats"),
        Triple("المفضلة والملاحظات", Icons.Filled.Favorite, "favorites"),
        Triple("البحث الشامل", Icons.Filled.Search, "search"),
        Triple("المصادر والتراخيص", Icons.Filled.Info, "sources"),
        Triple("الإعدادات", Icons.Filled.Settings, "settings"),
    )
    ZadScaffold("المزيد", nav, showBack = false) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            items.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { (t, ic, r) -> SectionTile(t, ic, Modifier.weight(1f)) { nav.go(r) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
