@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import com.zad.muslim.util.time
import com.zad.muslim.util.duration
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.zad.muslim.data.DayNote
import com.zad.muslim.data.DayNotesRepo
import com.zad.muslim.data.Occasion
import com.zad.muslim.data.Occasions
import com.zad.muslim.data.Prefs
import com.zad.muslim.notify.Alarms
import com.zad.muslim.prayer.DayTimes
import com.zad.muslim.prayer.Methods
import com.zad.muslim.prayer.Prayer
import com.zad.muslim.prayer.PrayerRepo
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.GoldSoft
import com.zad.muslim.ui.theme.Green700
import com.zad.muslim.ui.theme.Green900
import com.zad.muslim.ui.theme.Ivory
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import com.zad.muslim.util.TimeFmt
import com.zad.muslim.util.tr
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate

/** فتح إحالة نص من «تذكير اليوم»: الحديث في المكتبة، أو السورة في المصحف، أو الفتوى كاملة في نافذة. */
@Composable
private fun NoteItem(n: DayNote, nav: Nav, onFatwa: (DayNote) -> Unit) {
    val link = n.link ?: ""
    val surah = if (link.startsWith("surah:")) link.removePrefix("surah:").toIntOrNull() else null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
        when {
            surah != null -> nav.reader(surah, 1)
            link.startsWith("lib/") -> nav.go(link)
            else -> onFatwa(n)
        }
    }.padding(horizontal = 4.dp, vertical = 6.dp)) {
        Text(n.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text("«${n.excerpt}»", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))
        SourceLine(n.ref)
        if (surah != null) {
            Spacer(Modifier.height(6.dp))
            Button(onClick = { nav.reader(surah, 1) }, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                Icon(Icons.Filled.AutoStories, null); Spacer(Modifier.width(6.dp)); Text(tr("اقرأ سورة الكهف", "Read Surat al-Kahf"))
            }
        }
    }
}

@Composable
private fun FatwaDialog(n: DayNote?, onClose: () -> Unit) {
    if (n == null) return
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onClose, confirmButton = { TextButton(onClick = onClose) { Text(tr("إغلاق", "Close")) } },
        dismissButton = { TextButton(onClick = { shareText(ctx, n.title + "\n\n" + n.text + "\n\n" + n.ref + "\n\n— من تطبيق منهل المسلم") }) {
            Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text(tr("مشاركة", "Share")) } },
        title = { Text(n.title) },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { Text(n.text, style = MaterialTheme.typography.bodyLarge); SourceLine(n.ref) } })
}

/** بطاقة «تذكير اليوم» في الرئيسية: تظهر فقط في الأيام التي لها مناسبة، ويمكن إخفاؤها لليوم. */
@Composable
fun DayReminderCard(nav: Nav, date: LocalDate, tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val repo = remember { DayNotesRepo(ctx) }
    var hidden by remember(date) { mutableStateOf(prefs.dayCardHidden == date.toString()) }
    val occ = remember(date, tick) { Occasions.forDate(date, prefs.hijriAdjust) }
    var fatwa by remember { mutableStateOf<DayNote?>(null) }
    FatwaDialog(fatwa) { fatwa = null }
    val eid = occ.firstOrNull { Occasions.isEid(it) }
    if (eid != null) { EidCard(eid, repo.forOccasion(eid)) { fatwa = it }; Spacer(Modifier.height(12.dp)) }
    val rest = occ.filterNot { Occasions.isEid(it) }
    if (rest.isEmpty() || hidden) return
    Surface(Modifier.fillMaxWidth().testTag("day_card"), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Gold)) {
        Column(Modifier.padding(14.dp)) {
            rest.forEachIndexed { i, o ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarOrnament(18.dp); Spacer(Modifier.width(6.dp))
                    Text((if (i == 0) tr("تذكير اليوم · ", "Today · ") else "") + tr(o.ar, o.en), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (i == 0) IconButton(onClick = { shareDayCard(ctx, date, prefs.hijriAdjust, rest.map { it to repo.forOccasion(it) }) }, Modifier.testTag("day_share")) {
                        Icon(Icons.Filled.Share, tr("مشاركة التذكير", "Share reminder"), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (i == 0) IconButton(onClick = { hidden = true; prefs.dayCardHidden = date.toString() }) { Icon(Icons.Filled.Close, tr("إخفاء لليوم", "Hide for today")) }
                }
                repo.forOccasion(o).forEach { NoteItem(it, nav) { n -> fatwa = n } }
                if (i < rest.lastIndex) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** بطاقة المعايدة يوم العيد. */
@Composable
private fun EidCard(o: Occasion, notes: List<DayNote>, onFatwa: (DayNote) -> Unit) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFF6E9C8), Color(0xFFEBD49A)))).border(1.5.dp, Gold, RoundedCornerShape(20.dp))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(3) { StarOrnament(22.dp, Green900) } }
            Text(tr(o.ar, o.en), style = MaterialTheme.typography.labelLarge, color = Color(0xFF4A3B12), modifier = Modifier.padding(top = 6.dp))
            Text("عيدكم مبارك", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Green900, textAlign = TextAlign.Center)
            Text("تقبّل الله منا ومنكم", fontSize = 22.sp, color = Green900, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            notes.forEach { n ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onFatwa(n) }.padding(6.dp)) {
                    Text("«${n.excerpt}»", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF3D2F0B))
                    Text(n.ref, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5C4A1C))
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { shareGreeting(ctx) }, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Green900, contentColor = Ivory)) {
                Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text(tr("مشاركة المعايدة", "Share Eid greeting"))
            }
        }
    }
}

/** نص «تذكير اليوم» كما يظهر في البطاقة: المناسبة، ثم كل نص بعنوانه ومرجعه. */
internal fun dayCardText(date: LocalDate, adjust: Int, items: List<Pair<Occasion, List<DayNote>>>): String = buildString {
    val h = Hijri.of(date, adjust)
    append("تذكير اليوم – ").append(h.format()).append(" • ").append(Hijri.gregFormat(date)).append('\n')
    items.forEach { (o, notes) ->
        append('\n').append("🌙 ").append(o.ar).append('\n')
        notes.forEach { n ->
            append('\n').append(n.title).append('\n')
            append('«').append(n.excerpt).append('»').append('\n')
            append(n.ref).append('\n')
        }
    }
    append('\n').append("— من تطبيق منهل المسلم")
}

private fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun shareDayCard(ctx: Context, date: LocalDate, adjust: Int, items: List<Pair<Occasion, List<DayNote>>>) =
    shareText(ctx, dayCardText(date, adjust, items))

private fun shareGreeting(ctx: Context) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "عيدكم مبارك، تقبّل الله منا ومنكم")
    ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** بطاقة رمضان في الرئيسية: اليوم، والعد التنازلي للإفطار، وآخر وقت للسحور، ودعاء الإفطار. */
@Composable
fun RamadanCard(nav: Nav, date: LocalDate, now: ZonedDateTime, hasLoc: Boolean, tick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    if (!Occasions.isRamadan(date, prefs.hijriAdjust)) return
    val h = remember(date, tick) { Hijri.of(date, prefs.hijriAdjust) }
    val len = remember(h) { Hijri.monthLength(h) }
    val today = remember(date, tick, hasLoc) { if (hasLoc) PrayerRepo.day(ctx, date) else null }
    val tomorrow = remember(date, tick, hasLoc) { if (hasLoc) PrayerRepo.day(ctx, date.plusDays(1)) else null }
    val dua = remember(tick) { DayNotesRepo(ctx).notes("ramadan").firstOrNull() }
    var fatwa by remember { mutableStateOf<DayNote?>(null) }
    var askSuhoor by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.5.dp, Gold)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarOrnament(18.dp); Spacer(Modifier.width(6.dp))
                Text(tr("رمضان مبارك · اليوم ${h.day}", "Ramadan Mubarak · Day ${h.day}"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(daysLeft(len - h.day), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LinearProgressIndicator(progress = { h.day / len.toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp), color = Gold, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            if (today != null && tomorrow != null) {
                val iftar = today[Prayer.MAGHRIB]
                val fajrNext = if (now.isBefore(today[Prayer.FAJR])) today[Prayer.FAJR] else tomorrow[Prayer.FAJR]
                // آخر يوم من رمضان بعد المغرب: الغد عيد، فلا سحور
                val showSuhoor = !(h.day >= len && !now.isBefore(iftar))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Green900).padding(10.dp)) {
                        Text(tr("الإفطار · المغرب", "Iftar · Maghrib"), style = MaterialTheme.typography.labelMedium, color = GoldSoft)
                        Text(TimeFmt.time(iftar), style = MaterialTheme.typography.headlineSmall, color = Ivory, fontWeight = FontWeight.Bold)
                        Text(if (now.isBefore(iftar)) tr("بعد ", "in ") + TimeFmt.duration(Duration.between(now, iftar)) else tr("تقبّل الله صيامكم", "May Allah accept your fast"),
                            style = MaterialTheme.typography.bodySmall, color = Ivory)
                    }
                    if (showSuhoor) Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(10.dp)) {
                        Text(tr("السحور حتى أذان الفجر", "Suhoor until Fajr"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(TimeFmt.time(fajrNext), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                        Text(if (fajrNext.toLocalDate() == date) tr("اليوم", "today") else tr("صباح الغد", "tomorrow"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            } else {
                TextButton(onClick = { nav.go("location") }) { Text(tr("حدّد موقعك لعرض وقتي الإفطار والسحور ←", "Set your location to show iftar and suhoor times ←")) }
            }
            if (dua != null) NoteItem(dua, nav) { fatwa = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { nav.go("imsakiya") }, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) { Text(tr("الإمساكية", "Ramadan timetable")) }
                OutlinedButton(onClick = { askSuhoor = true }, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) {
                    Text(if (prefs.suhoorMin > 0) tr("السحور: قبل ${prefs.suhoorMin} د", "Suhoor: ${prefs.suhoorMin} min") else tr("تذكير السحور", "Suhoor reminder"))
                }
            }
        }
    }
    FatwaDialog(fatwa) { fatwa = null }
    if (askSuhoor) SuhoorDialog { askSuhoor = false }
    Spacer(Modifier.height(12.dp))
}

/** «باقي …» بصيغة العدد العربية الصحيحة. */
private fun daysLeft(n: Int): String = when {
    n <= 0 -> tr("آخر أيام رمضان", "Last day of Ramadan")
    n == 1 -> tr("باقي يوم واحد", "1 day left")
    n == 2 -> tr("باقي يومان", "2 days left")
    n <= 10 -> tr("باقي $n أيام", "$n days left")
    else -> tr("باقي $n يوماً", "$n days left")
}

/** اختيار تذكير السحور: متوقف أو قبل الفجر بـ ٣٠ / ٤٥ / ٦٠ دقيقة. */
@Composable
fun SuhoorDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var sel by remember { mutableIntStateOf(prefs.suhoorMin) }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(tr("تذكير السحور", "Suhoor reminder")) },
        text = {
            Column {
                Text(tr("إشعار قبل أذان الفجر في أيام رمضان.", "A notification before Fajr during Ramadan."), style = MaterialTheme.typography.bodySmall)
                listOf(0, 30, 45, 60).forEach { m ->
                    Row(Modifier.fillMaxWidth().clickable { sel = m }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(sel == m, { sel = m })
                        Text(if (m == 0) tr("متوقف", "Off") else tr("قبل الفجر بـ $m دقيقة", "$m minutes before Fajr"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { prefs.suhoorMin = sel; Alarms.scheduleAll(ctx); onClose() }) { Text(tr("حفظ", "Save")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("إلغاء", "Cancel")) } })
}

private data class ImsakRow(val day: Int, val date: LocalDate, val t: DayTimes)

/** الإمساكية: مواقيت رمضان كاملاً لموقع المستخدم وطريقة الحساب في الإعدادات، محسوبة على الجهاز. */
@Composable
fun ImsakiyaScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val prefs = app.prefs
    val today = LocalDate.now(PrayerRepo.zone(prefs))
    val hasLoc = remember(app.tick) { PrayerRepo.hasLocation(ctx) }
    var imsak by remember { mutableIntStateOf(prefs.imsakMin) }
    val h = remember(app.tick) { Hijri.of(today, prefs.hijriAdjust) }
    val year = if (h.month <= 9) h.year else h.year + 1
    val rows = remember(app.tick, hasLoc, year) {
        if (!hasLoc) emptyList() else {
            val start = Hijri.toGregorian(year, 9, 1, prefs.hijriAdjust)
            val len = runCatching { HijrahDate.of(year, 9, 1).lengthOfMonth() }.getOrDefault(30)
            (0 until len).map { i -> val d = start.plusDays(i.toLong()); ImsakRow(i + 1, d, PrayerRepo.day(ctx, d)) }
        }
    }
    val title = tr("إمساكية رمضان ${year}هـ", "Ramadan ${year} AH timetable")
    ZadScaffold(title, nav, actions = {
        if (rows.isNotEmpty()) IconButton(onClick = { shareImsakiya(ctx, title, rows, imsak, prefs.locName) }) { Icon(Icons.Filled.Share, tr("مشاركة كصورة", "Share as image")) }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!hasLoc) {
                EmptyState(tr("حدّد موقعك لعرض الإمساكية دون إنترنت", "Set your location to show the timetable offline"))
                Button(onClick = { nav.go("location") }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(tr("تحديد الموقع", "Set location")) }
                return@Column
            }
            FlowRow(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { nav.go("location") }, label = { Text(prefs.locName) }, leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(16.dp)) })
                AssistChip(onClick = { nav.go("prayer") }, label = { Text(Methods.byId(prefs.calcMethod).name) })
                FilterChip(imsak > 0, { imsak = if (imsak > 0) 0 else 10; prefs.imsakMin = imsak },
                    label = { Text(if (imsak > 0) tr("الإمساك: قبل الفجر بـ ١٠ د", "Imsak: 10 min before Fajr") else tr("عمود الإمساك: متوقف", "Imsak column: off")) })
            }
            Text(tr("يبدأ الصيام بأذان الفجر وينتهي بأذان المغرب. الأوقات محسوبة على الجهاز لموقعك وطريقة الحساب في الإعدادات.",
                "Fasting starts at Fajr and ends at Maghrib. Times are calculated on the device for your location and method."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            val cols = buildList {
                add(tr("رمضان", "Day")); if (imsak > 0) add(tr("الإمساك", "Imsak")); add(tr("الفجر", "Fajr")); add(tr("الظهر", "Dhuhr")); add(tr("العصر", "Asr")); add(tr("المغرب", "Maghrib")); add(tr("العشاء", "Isha"))
            }
            val state = rememberLazyListState(initialFirstVisibleItemIndex = rows.indexOfFirst { it.date == today }.coerceAtLeast(0))
            Column(Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))) {
                Row(Modifier.fillMaxWidth().background(Green900).padding(vertical = 10.dp, horizontal = 4.dp)) {
                    cols.forEachIndexed { i, c ->
                        Text(c, Modifier.weight(if (i == 0) 1.5f else 1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                            color = if (c == tr("الفجر", "Fajr") || c == tr("المغرب", "Maghrib")) Gold else Ivory, fontWeight = FontWeight.Bold)
                    }
                }
                LazyColumn(state = state) {
                    items(rows) { r ->
                        val isToday = r.date == today
                        val bg = when { isToday -> MaterialTheme.colorScheme.secondaryContainer; r.day % 2 == 0 -> MaterialTheme.colorScheme.surfaceContainer; else -> MaterialTheme.colorScheme.surface }
                        Row(Modifier.fillMaxWidth().background(bg).padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1.5f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${r.day}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text("${Hijri.weekdays[r.date.dayOfWeek.value - 1]} ${r.date.dayOfMonth}/${r.date.monthValue}", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            val cells = buildList {
                                if (imsak > 0) add(r.t[Prayer.FAJR].minusMinutes(imsak.toLong()) to false)
                                add(r.t[Prayer.FAJR] to true); add(r.t[Prayer.DHUHR] to false); add(r.t[Prayer.ASR] to false); add(r.t[Prayer.MAGHRIB] to true); add(r.t[Prayer.ISHA] to false)
                            }
                            cells.forEach { (t, em) ->
                                Text(TimeFmt.time(t), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (em || isToday) FontWeight.Bold else FontWeight.Normal, color = if (em) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** يرسم الإمساكية صورة ويشاركها (دون إنترنت). */
private fun shareImsakiya(ctx: Context, title: String, rows: List<ImsakRow>, imsak: Int, city: String) {
    val w = 1080; val rowH = 58; val top = 230; val h = top + rowH * (rows.size + 1) + 90
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.drawColor(0xFFFBF7EE.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT }
    p.color = 0xFF0E3B2E.toInt(); p.textSize = 54f; p.typeface = Typeface.DEFAULT_BOLD
    c.drawText(title, w / 2f, 90f, p)
    p.textSize = 34f; p.typeface = Typeface.DEFAULT; p.color = 0xFF8A6A22.toInt()
    c.drawText(city, w / 2f, 145f, p)
    val heads = buildList { add("رمضان"); if (imsak > 0) add("الإمساك"); add("الفجر"); add("الظهر"); add("العصر"); add("المغرب"); add("العشاء") }
    val weights = heads.mapIndexed { i, _ -> if (i == 0) 1.6f else 1f }
    val total = weights.sum(); val margin = 30f; val usable = w - 2 * margin
    // من اليمين إلى اليسار
    fun colX(i: Int): Float { var x = w - margin; for (k in 0 until i) x -= usable * weights[k] / total; return x - usable * weights[i] / total / 2 }
    p.color = 0xFF0E3B2E.toInt(); c.drawRect(margin, top.toFloat(), w - margin, (top + rowH).toFloat(), p)
    p.textSize = 30f; p.typeface = Typeface.DEFAULT_BOLD
    heads.forEachIndexed { i, s -> p.color = if (s == "الفجر" || s == "المغرب") 0xFFC9A24B.toInt() else 0xFFFBF7EE.toInt(); c.drawText(s, colX(i), top + rowH * 0.65f, p) }
    rows.forEachIndexed { r, row ->
        val y = top + rowH * (r + 1)
        p.color = if (r % 2 == 0) 0xFFFFFCF6.toInt() else 0xFFF3ECDD.toInt(); c.drawRect(margin, y.toFloat(), w - margin, (y + rowH).toFloat(), p)
        val vals = buildList {
            add("${row.day}  ${Hijri.weekdays[row.date.dayOfWeek.value - 1]} ${row.date.dayOfMonth}/${row.date.monthValue}")
            if (imsak > 0) add(TimeFmt.time(row.t[Prayer.FAJR].minusMinutes(imsak.toLong())))
            add(TimeFmt.time(row.t[Prayer.FAJR])); add(TimeFmt.time(row.t[Prayer.DHUHR])); add(TimeFmt.time(row.t[Prayer.ASR])); add(TimeFmt.time(row.t[Prayer.MAGHRIB])); add(TimeFmt.time(row.t[Prayer.ISHA]))
        }
        p.textSize = if (vals.size > 6) 26f else 28f
        vals.forEachIndexed { i, s ->
            val em = heads[i] == "الفجر" || heads[i] == "المغرب"
            p.typeface = if (em) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            p.color = if (em) 0xFF0E3B2E.toInt() else 0xFF1C2520.toInt()
            c.drawText(s, colX(i), y + rowH * 0.64f, p)
        }
    }
    p.textSize = 26f; p.typeface = Typeface.DEFAULT; p.color = 0xFF55605A.toInt()
    c.drawText("منهل المسلم", w / 2f, h - 40f, p)
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, "imsakiya.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
