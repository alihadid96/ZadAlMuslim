@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.ui.theme.LocalZadText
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
import com.zad.muslim.util.TimeFmt
import com.zad.muslim.util.tr
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

fun fmtTime(t: ZonedDateTime): String = TimeFmt.time(t)
fun fmtDuration(d: Duration): String = TimeFmt.duration(d)

@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val repo = LocalRepo.current
    val prefs = app.prefs
    val user = remember { UserDb.get(ctx) }
    val today = LocalDate.now(PrayerRepo.zone(prefs))
    val hijri = remember(app.tick) { Hijri.of(today, prefs.hijriAdjust) }
    val hasLoc = remember(app.tick) { PrayerRepo.hasLocation(ctx) }
    var now by remember { mutableStateOf(ZonedDateTime.now(PrayerRepo.zone(prefs))) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(PrayerRepo.zone(prefs)); delay(1000) } }
    val next = remember(app.tick, now.minute) { if (hasLoc) PrayerRepo.next(ctx) else null }
    val zikr = remember { repo.dailyZikr(today.dayOfYear) }
    val dAyah = remember(today) { repo.dailyAyah(today.dayOfYear) }
    val dHadith = remember(today) { repo.dailyHadith(today.dayOfYear) }
    val pagesToday = remember(app.tick) { user.pagesRead() }
    val groupsDone = remember(app.tick) { user.groupsDone() }

    ZadScaffold(tr("منهل المسلم", "Manhal Al Muslim"), nav, showBack = false, brand = true, actions = {
        IconButton(onClick = { nav.go("search") }) { Icon(Icons.Filled.Search, tr("بحث", "Search")) }
        IconButton(onClick = { nav.go("settings") }) { Icon(Icons.Filled.Settings, tr("الإعدادات", "Settings")) }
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
                    Text(tr("الصلاة القادمة", "Next prayer"), style = MaterialTheme.typography.labelMedium, color = GoldSoft)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(next.first.label, style = MaterialTheme.typography.displaySmall, color = Ivory)
                        Spacer(Modifier.width(12.dp))
                        Text(fmtTime(next.second), style = MaterialTheme.typography.headlineSmall, color = Gold)
                    }
                    Text(tr("بعد", "in") + " ${fmtDuration(Duration.between(now, next.second))} • ${prefs.locName}", style = MaterialTheme.typography.bodyMedium, color = Ivory.copy(alpha = 0.85f))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { nav.go("prayer") }) { Icon(Icons.Filled.Schedule, null); Spacer(Modifier.width(6.dp)); Text(tr("المواقيت", "Prayer times")) }
                        FilledTonalButton(onClick = { nav.go("qibla") }) { Icon(Icons.Filled.Explore, null); Spacer(Modifier.width(6.dp)); Text(tr("القبلة", "Qibla")) }
                    }
                } else {
                    Text(tr("حدّد موقعك لعرض مواقيت الصلاة واتجاه القبلة دون إنترنت", "Set your location to show prayer times and Qibla offline"), style = MaterialTheme.typography.bodyMedium, color = Ivory)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { nav.go("location") }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                        Icon(Icons.Filled.MyLocation, null); Spacer(Modifier.width(6.dp)); Text(tr("تحديد الموقع", "Set location"))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            // رمضان وتذكير اليوم (الجمعة، الأعياد، الأيام الفاضلة): تحت المواقيت مباشرة، ولا يظهران في الأيام العادية
            // ليلة العيد: تذكير العيد قبل بطاقة رمضان لأنه أهم ما في ذلك اليوم
            val eidEve = remember(today, app.tick) { com.zad.muslim.data.Occasions.forDate(today, prefs.hijriAdjust).any { it.id == "fitr_eve" } }
            if (eidEve) DayReminderCard(nav, today, app.tick)
            RamadanCard(nav, today, now, hasLoc, app.tick)
            if (!eidEve) DayReminderCard(nav, today, app.tick)
            val tiles = listOf(
                Triple(tr("القرآن الكريم", "Holy Quran"), Icons.Filled.AutoStories, "quran"),
                Triple(tr("الأذكار", "Adhkar"), Icons.Filled.Spa, "azkar"),
                Triple(tr("الكتب الستة", "The Six Books"), Icons.AutoMirrored.Filled.MenuBook, "lib"),
                Triple(tr("فقه العبادات", "Fiqh of worship"), Icons.Filled.LocalLibrary, "topics/fiqh"),
                Triple(tr("العقيدة", "Aqeedah"), Icons.Filled.Lightbulb, "topics/aqeedah"),
                Triple(tr("كتاب التوحيد وشرحه", "Kitab at-Tawhid"), Icons.Filled.Book, "book/tawhid"),
                Triple(tr("السيرة النبوية", "Seerah"), Icons.Filled.HistoryEdu, "books/seerah"),
                Triple(tr("أسماء الله الحسنى", "Names of Allah"), Icons.Filled.Star, "asma"),
                Triple(tr("مواقيت الصلاة", "Prayer times"), Icons.Filled.Schedule, "prayer"),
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
                        Text(tr("الورد القرآني اليوم", "Today's Quran reading"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(tr("${Arabic.digits(pagesToday)} / ${Arabic.digits(prefs.dailyPagesGoal)} صفحات", "$pagesToday / ${prefs.dailyPagesGoal} pages"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { (pagesToday.toFloat() / prefs.dailyPagesGoal.coerceAtLeast(1)).coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    val s = repo.surah(prefs.lastSurah)
                    OutlinedButton(onClick = { nav.reader(prefs.lastSurah, prefs.lastAyah) }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("متابعة القراءة: سورة ${s.name} – الآية ${Arabic.digits(prefs.lastAyah)}", "Continue: ${s.nameEn} ${s.id}:${prefs.lastAyah}"))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // الأذكار اليومية
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("متابعة الأذكار اليومية", "Daily adhkar"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    // أربعة أزرار متساوية العرض؛ يصغر الخط عند الحاجة بدل أن يتمدد الزر
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to tr("الصباح", "Morning"), 2 to tr("المساء", "Evening"), 3 to tr("النوم", "Sleep"), 8 to tr("بعد الصلاة", "After prayer")).forEach { (id, t) ->
                            FilterChip(selected = id in groupsDone, onClick = { nav.go("azkar/$id") }, modifier = Modifier.weight(1f),
                                label = { AutoSizeText(t, MaterialTheme.typography.labelLarge, Modifier.fillMaxWidth(), maxLines = 1) },
                                leadingIcon = { Icon(if (id in groupsDone) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, Modifier.size(14.dp)) })
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            DailyVerseCard(dAyah, dHadith, nav)
            Spacer(Modifier.height(12.dp))
            if (zikr != null) Card(onClick = { nav.go("zikr/${zikr.id}") }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { StarOrnament(16.dp); Spacer(Modifier.width(6.dp)); Text(tr("ذكر اليوم", "Dhikr of the day"), style = MaterialTheme.typography.titleSmall) }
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
    val ctx = LocalContext.current
    val items = listOf(
        Triple(tr("مواقيت الصلاة", "Prayer times"), Icons.Filled.Schedule, "prayer"),
        Triple(tr("اتجاه القبلة", "Qibla"), Icons.Filled.Explore, "qibla"),
        Triple(tr("التقويم الهجري", "Hijri calendar"), Icons.Filled.DateRange, "calendar"),
        Triple(tr("إمساكية رمضان", "Ramadan timetable"), Icons.Filled.NightsStay, "imsakiya"),
        Triple(tr("قضاء الصلوات الفائتة", "Missed prayers"), Icons.Filled.Calculate, "qada"),
        Triple(tr("سجود السهو وصلاة المسافر", "Sahw & travel prayer"), Icons.Filled.Luggage, "sahw_safar"),
        Triple(tr("فقه العبادات", "Fiqh of worship"), Icons.Filled.LocalLibrary, "topics/fiqh"),
        Triple(tr("العقيدة الإسلامية", "Islamic creed"), Icons.Filled.Lightbulb, "topics/aqeedah"),
        Triple(tr("كتاب التوحيد وشرحه", "Kitab at-Tawhid"), Icons.Filled.Book, "book/tawhid"),
        Triple(tr("السيرة النبوية", "Seerah"), Icons.Filled.HistoryEdu, "books/seerah"),
        Triple(tr("تعليم المسلم الجديد", "New Muslim guide"), Icons.Filled.School, "topics/newmuslim"),
        Triple(tr("أسماء الله الحسنى", "Names of Allah"), Icons.Filled.Star, "asma"),
        Triple(tr("المكتبة الحديثية", "Hadith library"), Icons.Filled.LocalLibrary, "lib"),
        Triple(tr("المسبحة", "Tasbeeh"), Icons.Filled.TouchApp, "tasbeeh"),
        Triple(tr("المهام العبادية", "Worship tasks"), Icons.Filled.CheckBox, "tasks"),
        Triple(tr("الإحصائيات", "Statistics"), Icons.Filled.BarChart, "stats"),
        Triple(tr("المفضلة والملاحظات", "Favorites & notes"), Icons.Filled.Favorite, "favorites"),
        Triple(tr("البحث الشامل", "Search"), Icons.Filled.Search, "search"),
        Triple(tr("المصادر والتراخيص", "Sources & licenses"), Icons.Filled.Info, "sources"),
        Triple(tr("الإعدادات", "Settings"), Icons.Filled.Settings, "settings"),
        Triple(tr("تواصل معنا", "Contact us"), Icons.Filled.Email, "contact"),
    )
    ZadScaffold(tr("المزيد", "More"), nav, showBack = false) { pad ->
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

@Composable
fun ContactScreen(nav: Nav) {
    val ctx = LocalContext.current
    ZadScaffold(tr("تواصل معنا", "Contact us"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            HeroCard {
                Text(tr("تواصل معنا", "Contact us"), style = MaterialTheme.typography.titleLarge, color = Ivory)
                Spacer(Modifier.height(14.dp))
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Column(Modifier.fillMaxWidth()) {
                        Text("Name: ${Contact.NAME}", style = MaterialTheme.typography.titleMedium, color = Ivory)
                        Spacer(Modifier.height(6.dp))
                        Text("Email: ${Contact.EMAIL}", style = MaterialTheme.typography.titleMedium, color = Gold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { Share.copy(ctx, Contact.EMAIL) }) { Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(tr("نسخ الإيميل", "Copy email")) }
                OutlinedButton(onClick = { Contact.email(ctx) }) { Icon(Icons.Filled.Email, null); Spacer(Modifier.width(6.dp)); Text(tr("مراسلة", "Send email")) }
            }
            Spacer(Modifier.height(20.dp))
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(tr("لا تنسونا من صالح دعائكم بالهداية والتوفيق والثبات.", "Please remember us in your duas, asking Allah for guidance and steadfastness."),
                    Modifier.padding(18.dp).fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

object Contact {
    const val NAME = "Ali Hadid"
    const val EMAIL = "eng.alihadid@gmail.com"

    fun email(ctx: android.content.Context) {
        val i = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$EMAIL"))
            .putExtra(android.content.Intent.EXTRA_SUBJECT, "منهل المسلم – Manhal Al Muslim")
        runCatching { ctx.startActivity(android.content.Intent.createChooser(i, tr("تواصل معنا", "Contact us")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { android.widget.Toast.makeText(ctx, EMAIL, android.widget.Toast.LENGTH_LONG).show() }
    }
}

/** بطاقة «آية اليوم» و«حديث اليوم» مع زر المشاركة (صورة أو نص أو نسخ). */
@Composable
private fun DailyVerseCard(ayah: com.zad.muslim.data.Zikr?, hadith: com.zad.muslim.data.Hadith?, nav: Nav) {
    if (ayah == null && hadith == null) return
    var tab by rememberSaveable { mutableIntStateOf(if (ayah != null) 0 else 1) }
    var share by remember { mutableStateOf<ShareCard?>(null) }
    val qSize = LocalZadText.current.quranSize
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ayah != null) FilterChip(tab == 0, { tab = 0 }, label = { Text(tr("آية اليوم", "Verse of the day")) })
                Spacer(Modifier.width(8.dp))
                if (hadith != null) FilterChip(tab == 1, { tab = 1 }, label = { Text(tr("حديث اليوم", "Hadith of the day")) })
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    share = if (tab == 0 && ayah != null) ShareCard("آية", ayah.text, ayah.reference.replace("، الآية", " • الآية"), quran = true,
                        plain = "﴿${com.zad.muslim.util.Arabic.quranForExport(ayah.text)}﴾\n[${ayah.reference}]")
                    else hadith?.let { ShareCard("حديث", it.text, it.sourceLabel, quran = false, plain = "${it.text}\n\n[${it.sourceLabel}]",
                        grade = it.grade?.takeIf { g -> g.isNotBlank() }?.let { g -> "الحكم: $g" }) }
                }, modifier = Modifier.testTag("daily_share")) { Icon(Icons.Filled.Share, tr("مشاركة", "Share"), tint = MaterialTheme.colorScheme.primary) }
            }
            if (tab == 0 && ayah != null) {
                Text(ayah.text, Modifier.fillMaxWidth().clickable { nav.go("zikr/${ayah.id}") }, style = androidx.compose.ui.text.TextStyle(fontFamily = QuranFont,
                    fontSize = (qSize * 0.85f).sp, lineHeight = (qSize * 1.7f).sp, textAlign = TextAlign.Center))
                SourceLine(ayah.reference)
            } else if (hadith != null) {
                Text(hadith.text, Modifier.fillMaxWidth().clickable { nav.go("hadith/${hadith.id}") }, style = MaterialTheme.typography.bodyLarge, maxLines = 9,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                SourceLine(hadith.sourceLabel)
            }
        }
    }
    share?.let { ShareSheet(it, onDismiss = { share = null }) }
}
