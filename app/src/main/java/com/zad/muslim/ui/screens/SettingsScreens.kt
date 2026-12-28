@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zad.muslim.ui.screens

import com.zad.muslim.util.gregFormat
import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.ContentUpdater
import com.zad.muslim.data.UserDb
import com.zad.muslim.notify.Alarms
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.QuranFont
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import com.zad.muslim.util.tr
import com.zad.muslim.widget.ZadWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun SectionTitle(t: String) {
    Text(t, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

private fun hm(min: Int) = com.zad.muslim.util.TimeFmt.minutes(min)

@Composable
fun SettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val p = app.prefs
    val scope = rememberCoroutineScope()
    var theme by remember { mutableStateOf(p.theme) }
    var scale by remember { mutableFloatStateOf(p.textScale) }
    var qsize by remember { mutableIntStateOf(p.quranFont) }
    var madhab by remember { mutableStateOf(p.madhab) }
    var vibrate by remember { mutableStateOf(p.vibrate) }
    var mOn by remember { mutableStateOf(p.azkarMorningOn) }
    var eOn by remember { mutableStateOf(p.azkarEveningOn) }
    var mMin by remember { mutableIntStateOf(p.azkarMorningMin) }
    var eMin by remember { mutableIntStateOf(p.azkarEveningMin) }
    var goal by remember { mutableIntStateOf(p.dailyPagesGoal) }
    var picking by remember { mutableStateOf<String?>(null) }
    var ikReady by remember { mutableStateOf(ContentDb.ibnKathirReady(ctx)) }
    var ikProgress by remember { mutableStateOf<Float?>(null) }
    var updateMsg by remember { mutableStateOf<String?>(null) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    val user = remember { UserDb.get(ctx) }
    var lang by remember { mutableStateOf(p.lang) }
    var h12 by remember { mutableStateOf(p.use12h) }
    var adhanMode by remember { mutableStateOf(p.adhanMode) }
    var voice by remember { mutableIntStateOf(p.adhanVoice) }
    var fajr by remember { mutableStateOf(p.fajrAdhan) }
    var playing by remember { mutableStateOf<Int?>(null) }
    var inSilent by remember { mutableStateOf(p.adhanInSilent) }
    var askSilent by remember { mutableStateOf(false) }
    var endRem by remember { mutableStateOf(p.endReminder) }
    var dayNotify by remember { mutableStateOf(p.dayNotesNotify) }
    var suhoorDlg by remember { mutableStateOf(false) }
    var showEn by remember { mutableStateOf(p.showTranslation) }
    DisposableEffect(Unit) { onDispose { com.zad.muslim.notify.Adhan.stopPreview() } }

    fun reschedule() { Alarms.scheduleAll(ctx); ZadWidget.updateAll(ctx) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reschedule() }
    var lastBackup by remember { mutableLongStateOf(p.lastBackup) }
    var confirmRestore by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(user.exportJson(p).toByteArray()) }
            p.lastBackup = System.currentTimeMillis(); lastBackup = p.lastBackup
            Toast.makeText(ctx, "تم حفظ النسخة الاحتياطية", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(ctx, "تعذّر الحفظ: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            // حد أعلى للحجم: النسخة الحقيقية لا تتجاوز بضع مئات من الكيلوبايت
            val txt = ctx.contentResolver.openInputStream(uri)!!.use { s ->
                val bytes = s.readNBytesCompat(10 * 1024 * 1024 + 1)
                require(bytes.size <= 10 * 1024 * 1024) { "الملف أكبر من المتوقع" }
                String(bytes, Charsets.UTF_8)
            }
            user.importJson(txt, p); app.refresh(); reschedule()
            Toast.makeText(ctx, "تمت الاستعادة", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(ctx, "ملف غير صالح: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    fun askNotif() { if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else reschedule() }

    ZadScaffold(tr("الإعدادات", "Settings"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 32.dp)) {
            SectionTitle(tr("اللغة", "Language"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ar" to "العربية", "en" to "English").forEach { (k, t) ->
                    FilterChip(lang == k, { lang = k; p.lang = k; app.refresh(); reschedule() }, label = { Text(t) })
                }
            }
            Text(tr("تُترجم القوائم والأزرار، وتظهر ترجمة معاني القرآن (Saheeh International) تحت الآيات. تبقى النصوص الشرعية بالعربية.",
                "Menus and buttons are translated, and the Saheeh International translation of the meanings appears under each verse. Religious texts stay in Arabic."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle(tr("الوقت", "Time"))
            SwitchRow(tr("نظام 12 ساعة", "12-hour clock"), tr("عند الإيقاف تُعرض الأوقات بنظام 24 ساعة", "When off, times use the 24-hour clock"), h12) {
                h12 = it; p.use12h = it; app.refresh(); ZadWidget.updateAll(ctx)
            }

            SectionTitle(tr("الأذان وتنبيهات الصلاة", "Adhan & prayer alerts"))
            listOf("off" to tr("متوقف", "Off"), "notify" to tr("إشعار فقط عند دخول الوقت", "Notification only"), "sound" to tr("الأذان بالصوت", "Play the adhan")).forEach { (k, t) ->
                val pick = {
                    if (k == "sound" && adhanMode != "sound") askSilent = true
                    adhanMode = k; p.adhanMode = k
                    if (k != "off") askNotif() else reschedule()
                }
                Row(Modifier.fillMaxWidth().clickable { pick() }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(adhanMode == k, { pick() })
                    Text(t, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (adhanMode == "sound") {
                Text(tr("صوت الأذان", "Adhan voice"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                com.zad.muslim.notify.Adhan.voices.forEachIndexed { i, v ->
                    Row(Modifier.fillMaxWidth().clickable { voice = i; p.adhanVoice = i }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(voice == i, { voice = i; p.adhanVoice = i })
                        Text(tr(v.ar, v.en), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = {
                            if (playing == i) { com.zad.muslim.notify.Adhan.stopPreview(); playing = null }
                            else { com.zad.muslim.notify.Adhan.playPreview(ctx, i); playing = i }
                        }) { Icon(if (playing == i) Icons.Filled.Stop else Icons.Filled.PlayArrow, tr("معاينة", "Preview")) }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("أذان خاص لصلاة الفجر", "Special Fajr adhan"), style = MaterialTheme.typography.bodyMedium)
                        Text(tr("أذان الحرم المكي للفجر، وفيه «الصلاة خير من النوم»", "Makkah Fajr adhan, with «as-salatu khayrun min an-nawm»"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        if (playing == -2) { com.zad.muslim.notify.Adhan.stopPreview(); playing = null }
                        else { com.zad.muslim.notify.Adhan.playPreviewOf(ctx, com.zad.muslim.notify.Adhan.fajrVoice); playing = -2 }
                    }) { Icon(if (playing == -2) Icons.Filled.Stop else Icons.Filled.PlayArrow, tr("معاينة", "Preview")) }
                    Switch(fajr, { fajr = it; p.fajrAdhan = it })
                }
                SwitchRow(tr("تشغيل الأذان في الوضع الصامت والاهتزاز", "Play the adhan in silent/vibrate mode"),
                    tr("عند الإيقاف: إذا كان الهاتف صامتاً أو على الاهتزاز يظهر إشعار فقط", "When off: only a notification is shown if the phone is silent or on vibrate"), inSilent) {
                    inSilent = it; p.adhanInSilent = it
                }
                Text(tr("يُشغَّل الأذان كاملاً عند دخول الوقت على صوت المنبّه، ويمكن إيقافه من الإشعار في الهاتف أو الساعة.",
                    "The full adhan plays on the alarm volume and can be stopped from the notification on the phone or watch."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (askSilent) {
                AlertDialog(
                    onDismissRequest = { askSilent = false },
                    title = { Text(tr("الأذان في الوضع الصامت", "Adhan in silent mode")) },
                    text = { Text(tr("هل تريد أن يعمل الأذان بالصوت حتى لو كان الهاتف على الوضع الصامت أو الاهتزاز؟",
                        "Should the adhan play even when the phone is on silent or vibrate?")) },
                    confirmButton = { TextButton(onClick = { inSilent = true; p.adhanInSilent = true; askSilent = false }) { Text(tr("نعم، يعمل دائماً", "Yes, always")) } },
                    dismissButton = { TextButton(onClick = { inSilent = false; p.adhanInSilent = false; askSilent = false }) { Text(tr("لا، احترم الوضع الصامت", "No, respect silent mode")) } },
                )
            }
            if (adhanMode != "off") TextButton(onClick = { nav.go("prayer") }) { Text(tr("اختيار الصلوات التي يُنبَّه لها ←", "Choose which prayers to alert ←")) }
            SwitchRow(tr("تذكير قبل خروج وقت الصلاة بـ٣٠ دقيقة", "Reminder 30 minutes before a prayer time ends"),
                tr("الفجر قبل الشروق، والظهر قبل العصر، والعصر قبل المغرب، والمغرب قبل العشاء، والعشاء قبل منتصف الليل", "Fajr before sunrise, Dhuhr before Asr, Asr before Maghrib, Maghrib before Isha, Isha before midnight"), endRem) {
                endRem = it; p.endReminder = it
                if (it) askNotif() else reschedule()
            }

            SectionTitle(tr("الوضع الصامت وقت الصلاة", "Silent at prayer time"))
            SilentSettingsSection(p) { if (p.silentOn) askNotif() else reschedule() }

            SectionTitle(tr("تذكير اليوم ورمضان", "Daily reminders & Ramadan"))
            SwitchRow(tr("إشعار بتذكير اليوم", "Notify me of the day's reminder"),
                tr("الجمعة، والأعياد، ويوم عرفة، والعشر، وصيام الغد… الساعة ٩ صباحاً. البطاقة في الرئيسية تظهر دائماً.",
                    "Friday, Eids, Arafah, the blessed tens, tomorrow's fasting… at 9 AM. The home card always shows."), dayNotify) {
                dayNotify = it; p.dayNotesNotify = it
                if (it) askNotif() else reschedule()
            }
            TextButton(onClick = { suhoorDlg = true }) {
                Text(if (p.suhoorMin > 0) tr("تذكير السحور: قبل الفجر بـ ${p.suhoorMin} دقيقة ←", "Suhoor reminder: ${p.suhoorMin} min before Fajr ←")
                     else tr("تذكير السحور في رمضان: متوقف ←", "Suhoor reminder in Ramadan: off ←"))
            }
            if (suhoorDlg) SuhoorDialog { suhoorDlg = false; askNotif() }
            TextButton(onClick = { nav.go("imsakiya") }) { Text(tr("إمساكية رمضان ←", "Ramadan timetable ←")) }

            SectionTitle(tr("المظهر", "Appearance"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to tr("حسب النظام", "System"), "light" to tr("نهاري", "Light"), "dark" to tr("ليلي", "Dark")).forEach { (k, t) ->
                    FilterChip(theme == k, { theme = k; p.theme = k; app.refresh() }, label = { Text(t) })
                }
            }
            Text("حجم خط النصوص: ${Arabic.digits((scale * 100).roundToInt())}٪", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
            Slider(scale, { scale = it }, valueRange = 0.85f..1.5f, onValueChangeFinished = { p.textScale = scale; app.refresh() })
            Text("حجم خط المصحف: ${Arabic.digits(qsize)}", style = MaterialTheme.typography.bodyMedium)
            Slider(qsize.toFloat(), { qsize = it.roundToInt() }, valueRange = 18f..44f, onValueChangeFinished = { p.quranFont = qsize; app.refresh() })
            Text(tr("في صفحات المصحف: الحجم الافتراضي (٢٦) يطابق المصحف المطبوع، وما فوقه يكبّر الخط داخل الصفحة نفسها وتُمرَّر للأسفل. وفي الوضع الأفقي تبقى الأسطر مطابقة بخط أكبر.",
                "Mushaf pages: the default size (26) matches the printed page; larger sizes enlarge the text within the same page, scrolling down. In landscape the printed lines stay, larger."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ", style = TextStyle(fontFamily = QuranFont, fontSize = qsize.sp))

            SectionTitle(tr("تذكير الأذكار", "Adhkar reminders"))
            if (Build.VERSION.SDK_INT >= 33) TextButton(onClick = { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("منح إذن الإشعارات") }
            SwitchRow("تذكير أذكار الصباح", "الساعة ${hm(mMin)} – اضغط على الوقت لتغييره", mOn) { mOn = it; p.azkarMorningOn = it; reschedule() }
            TextButton(onClick = { picking = "m" }) { Text("تغيير وقت أذكار الصباح (${hm(mMin)})") }
            SwitchRow("تذكير أذكار المساء", "الساعة ${hm(eMin)}", eOn) { eOn = it; p.azkarEveningOn = it; reschedule() }
            TextButton(onClick = { picking = "e" }) { Text("تغيير وقت أذكار المساء (${hm(eMin)})") }
            TextButton(onClick = { nav.go("prayer") }) { Text(tr("طريقة حساب المواقيت ←", "Prayer time calculation ←")) }
            SwitchRow("الاهتزاز مع العدّاد", checked = vibrate) { vibrate = it; p.vibrate = it }

            SectionTitle(tr("القرآن", "Quran"))
            SwitchRow(tr("إظهار الترجمة الإنكليزية تحت الآيات", "Show English translation under verses"), "Saheeh International", showEn || lang == "en") {
                showEn = it; p.showTranslation = it; app.refresh()
            }
            Text("هدف الورد اليومي: ${Arabic.digits(goal)} صفحات", style = MaterialTheme.typography.bodyMedium)
            Slider(goal.toFloat(), { goal = it.roundToInt() }, valueRange = 1f..40f, onValueChangeFinished = { p.dailyPagesGoal = goal; app.refresh() })

            SectionTitle(tr("المحتوى", "Content"))
            Text("تفسير ابن كثير: ${if (ikReady) "مفعّل (≈٢٦ م.ب)" else "غير مفعّل"}", style = MaterialTheme.typography.bodyMedium)
            val ip = ikProgress
            if (ip != null) LinearProgressIndicator(progress = { ip }, Modifier.fillMaxWidth())
            else Row {
                if (!ikReady) Button(onClick = {
                    ikProgress = 0f
                    scope.launch(Dispatchers.IO) { runCatching { ContentDb.installIbnKathir(ctx) { ikProgress = it } }; ikReady = ContentDb.ibnKathirReady(ctx); ikProgress = null }
                }) { Text("تفعيل (دون إنترنت)") }
                else OutlinedButton(onClick = { ContentDb.removeIbnKathir(ctx); ikReady = false }) { Text("إزالة لتوفير المساحة") }
            }
            Spacer(Modifier.height(8.dp))
            Text("إصدار قاعدة المحتوى: ${Arabic.digits(p.contentVersion)}", style = MaterialTheme.typography.bodyMedium)
            val up = updateProgress
            if (up != null) LinearProgressIndicator(progress = { up }, Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                updateMsg = "جارٍ التحقق…"
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { ContentUpdater.check() } }
                    val info = r.getOrNull()
                    if (r.isFailure) updateMsg = "تعذّر الاتصال. التطبيق يعمل كاملاً دون إنترنت."
                    else if (info == null || info.version <= p.contentVersion) updateMsg = "المحتوى محدّث."
                    else {
                        updateMsg = "يتوفر تحديث (${info.notes}). جارٍ التنزيل…"; updateProgress = 0f
                        val res = withContext(Dispatchers.IO) { runCatching { ContentUpdater.install(ctx, info) { updateProgress = it } } }
                        updateProgress = null
                        updateMsg = if (res.isSuccess) "تم تحديث المحتوى إلى الإصدار ${info.version}" else "فشل التحديث: ${res.exceptionOrNull()?.message}"
                        app.refresh()
                    }
                }
            }) { Text("التحقق من تحديث المحتوى (يتطلب إنترنت)") }
            updateMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

            SectionTitle(tr("النسخ الاحتياطي", "Backup"))
            Text("يشمل المفضلة والعلامات والملاحظات وتقدم الأذكار والقراءة والمهام، ومتابعة قضاء الصلوات، والإعدادات (ومنها الموقع والأذان والوضع الصامت). يُحفظ في ملف على جهازك فقط، فاحفظه في مكان آمن (مثل Google Drive أو بإرساله لنفسك) لتستعيده على هاتف جديد.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (lastBackup > 0) "آخر نسخة: ${java.time.Instant.ofEpochMilli(lastBackup).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { Hijri.gregFormat(it) }}" else "لم تحفظ نسخة احتياطية بعد.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exporter.launch("manhal-backup-${java.time.LocalDate.now()}.json") }) { Text("تصدير") }
                OutlinedButton(onClick = { confirmRestore = true }) { Text("استعادة") }
            }
            if (confirmRestore) AlertDialog(onDismissRequest = { confirmRestore = false },
                title = { Text("استعادة نسخة احتياطية") },
                text = { Text("ستحلّ بيانات الملف محل المفضلة والعلامات والملاحظات والإعدادات الحالية على هذا الهاتف. هل تريد المتابعة؟") },
                confirmButton = { TextButton(onClick = { confirmRestore = false; importer.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("اختيار الملف") } },
                dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("إلغاء") } })

            SectionTitle(tr("حول التطبيق", "About"))
            TextButton(onClick = { nav.go("sources") }) { Text(tr("المصادر الشرعية والتراخيص ←", "Sources & licenses ←")) }
            OutlinedButton(onClick = { nav.go("contact") }) {
                Icon(Icons.Filled.Email, null); Spacer(Modifier.width(6.dp)); Text(tr("تواصل معنا", "Contact us"))
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(com.zad.muslim.ui.theme.Green900), contentAlignment = Alignment.Center) {
                    Icon(androidx.compose.ui.res.painterResource(com.zad.muslim.R.drawable.ic_logo), null, Modifier.size(38.dp), tint = com.zad.muslim.ui.theme.Gold)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("منهل المسلم", style = MaterialTheme.typography.titleMedium)
                    Text("Manhal Al Muslim • ${tr("الإصدار", "Version")} 1.10.3", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(tr("منهلٌ صافٍ من العلم النافع، والذكر الدائم، والعبادة على بصيرة.\nلا إعلانات، ولا جمع لأي بيانات. يعمل دون إنترنت.",
                "A pure spring of beneficial knowledge, constant remembrance and informed worship.\nNo ads, no data collection. Works offline."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }

    picking?.let { which ->
        val init = if (which == "m") mMin else eMin
        val st = rememberTimePickerState(init / 60, init % 60, !p.use12h)
        AlertDialog(onDismissRequest = { picking = null }, confirmButton = {
            TextButton(onClick = {
                val v = st.hour * 60 + st.minute
                if (which == "m") { mMin = v; p.azkarMorningMin = v } else { eMin = v; p.azkarEveningMin = v }
                reschedule(); picking = null
            }) { Text("حفظ") }
        }, dismissButton = { TextButton(onClick = { picking = null }) { Text("إلغاء") } }, text = { TimePicker(st) })
    }
}

@Composable
fun SourcesScreen(nav: Nav) {
    val repo = LocalRepo.current
    ZadScaffold(com.zad.muslim.util.tr("المصادر والتراخيص", "Sources & licenses"), nav) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                NoticeCard("كل نص شرعي في التطبيق منقول حرفياً من مصدر منشور ومسجَّل أدناه، ولا يحتوي التطبيق على أي نص شرعي مولَّد آلياً. لم توضع علامة «مراجَع شرعياً» على أي محتوى لعدم إجراء مراجعة بشرية بعد؛ ويُنصح بمراجعة المحتوى من طالب علم مختص قبل النشر العام.")
                Spacer(Modifier.height(10.dp))
            }
            items(repo.sources) { s ->
                Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(s.title, style = MaterialTheme.typography.titleMedium)
                        Text(s.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        Text("المصدر الرقمي: ${s.origin}", style = MaterialTheme.typography.bodySmall)
                        Text(s.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("الخطوط", style = MaterialTheme.typography.titleMedium)
                Text("Amiri Quran (خالد حسني) – رخصة SIL OFL 1.1\nCairo وNoto Naskh Arabic – رخصة SIL OFL 1.1", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024)
    while (out.size() < max) {
        val n = read(b, 0, minOf(b.size, max - out.size()))
        if (n <= 0) break
        out.write(b, 0, n)
    }
    return out.toByteArray()
}
