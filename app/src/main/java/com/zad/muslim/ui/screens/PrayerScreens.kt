@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zad.muslim.data.Prefs
import com.zad.muslim.notify.Alarms
import com.zad.muslim.prayer.*
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.Green900
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import com.zad.muslim.util.tr
import com.zad.muslim.widget.ZadWidget
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

private fun afterChange(ctx: Context, app: AppState) {
    Alarms.scheduleAll(ctx); ZadWidget.updateAll(ctx); app.refresh()
}

@Composable
fun PrayerScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val p = app.prefs
    if (!PrayerRepo.hasLocation(ctx)) { LocationScreen(nav); return }
    var now by remember { mutableStateOf(ZonedDateTime.now(PrayerRepo.zone(p))) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(PrayerRepo.zone(p)); delay(1000) } }
    val today = remember(app.tick, now.toLocalDate()) { PrayerRepo.day(ctx, now.toLocalDate()) }
    val next = remember(app.tick, now.minute) { PrayerRepo.next(ctx) }
    var showSettings by remember { mutableStateOf(false) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { afterChange(ctx, app) }

    ZadScaffold(tr("مواقيت الصلاة", "Prayer times"), nav, actions = {
        IconButton(onClick = { nav.go("prayer/month") }) { Icon(Icons.Filled.DateRange, "جدول شهري") }
        IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Tune, "طريقة الحساب") }
    }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            HeroCard {
                Text(p.locName, style = MaterialTheme.typography.titleMedium, color = com.zad.muslim.ui.theme.Ivory)
                Text("${Hijri.of(now.toLocalDate(), p.hijriAdjust).format()} • ${Hijri.gregFormat(now.toLocalDate())}", style = MaterialTheme.typography.bodySmall, color = com.zad.muslim.ui.theme.GoldSoft)
                Spacer(Modifier.height(10.dp))
                Text("${tr("${next.first.ar} بعد", "${next.first.en} in")}", style = MaterialTheme.typography.labelLarge, color = com.zad.muslim.ui.theme.GoldSoft)
                Text(fmtDuration(Duration.between(now, next.second)), style = MaterialTheme.typography.displaySmall, color = Gold)
                Text("${Methods.byId(p.calcMethod).name} • العصر: ${if (p.asrHanafi) "الحنفية" else "الجمهور"}", style = MaterialTheme.typography.labelSmall, color = com.zad.muslim.ui.theme.Ivory.copy(alpha = .8f))
            }
            Spacer(Modifier.height(12.dp))
            if (p.adhanMode == "off") {
                NoticeCard(tr("تنبيهات الأذان متوقفة. يمكنك تفعيل الإشعار أو الأذان بالصوت من الإعدادات، ثم اختيار الصلوات بأيقونة الجرس.",
                    "Adhan alerts are off. Enable a notification or the adhan sound in Settings, then choose prayers with the bell icon."))
                TextButton(onClick = { nav.go("settings") }) { Text(tr("فتح الإعدادات", "Open settings")) }
            }
            Prayer.values().forEach { pr ->
                val t = today[pr]
                val isNext = pr == next.first && next.second == t
                var on by remember(app.tick) { mutableStateOf(p.prayerAlert(pr.key)) }
                Surface(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(16.dp),
                    color = if (isNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNext) Gold else MaterialTheme.colorScheme.outline.copy(alpha = .35f))) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(pr.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold)
                        Text(fmtTime(t), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = {
                            on = !on; p.setPrayerAlert(pr.key, on)
                            if (on && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else afterChange(ctx, app)
                        }) { Icon(if (on) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff, "تنبيه", tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (p.adhanMode != "off") AdhanOnTimeCard()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { nav.go("location") }, Modifier.weight(1f)) { Icon(Icons.Filled.LocationOn, null); Spacer(Modifier.width(4.dp)); Text(tr("تغيير الموقع", "Change location")) }
                OutlinedButton(onClick = { nav.go("qibla") }, Modifier.weight(1f)) { Icon(Icons.Filled.Explore, null); Spacer(Modifier.width(4.dp)); Text(tr("القبلة", "Qibla")) }
            }
            Spacer(Modifier.height(8.dp))
            NoticeCard("تُحسب المواقيت فلكياً على الجهاز دون إنترنت. قد تختلف دقيقة أو دقيقتين عن التقويم الرسمي في بلدك؛ اختر طريقة الحساب المعتمدة محلياً، ويمكنك ضبط كل صلاة بالدقائق.")
        }
    }
    if (showSettings) PrayerSettingsSheet { showSettings = false; afterChange(ctx, app) }
}

@Composable
fun PrayerSettingsSheet(onDismiss: () -> Unit) {
    val p = LocalApp.current.prefs
    var method by remember { mutableStateOf(p.calcMethod) }
    var hanafi by remember { mutableStateOf(p.asrHanafi) }
    var high by remember { mutableStateOf(p.highLat) }
    var pre by remember { mutableIntStateOf(p.preAlertMin) }
    val offsets = remember { mutableStateMapOf<String, Int>().apply { Prayer.values().forEach { put(it.key, p.offset(it.key)) } } }
    ModalBottomSheet(onDismissRequest = {
        p.calcMethod = method; p.asrHanafi = hanafi; p.highLat = high; p.preAlertMin = pre
        offsets.forEach { (k, v) -> p.setOffset(k, v) }; onDismiss()
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 30.dp)) {
            Text("طريقة الحساب", style = MaterialTheme.typography.titleMedium)
            Methods.all.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(method == m.id, { method = m.id })
                    Text("${m.name}  (الفجر ${m.fajr}° • العشاء ${m.isha?.let { "$it°" } ?: "${m.ishaMinutes} دقيقة بعد المغرب"})", style = MaterialTheme.typography.bodyMedium)
                }
            }
            OrnamentDivider()
            Text("حساب العصر", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(!hanafi, { hanafi = false }); Text("الجمهور – ظل الشيء مثله") }
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(hanafi, { hanafi = true }); Text("الحنفية – ظل الشيء مثلاه") }
            OrnamentDivider()
            Text("خطوط العرض العليا", style = MaterialTheme.typography.titleMedium)
            listOf("angle" to "نسبة الزاوية", "middle" to "منتصف الليل", "seventh" to "سُبع الليل", "none" to "بدون تعديل").forEach { (k, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(high == k, { high = k }); Text(t) }
            }
            OrnamentDivider()
            Text("التنبيه قبل الصلاة: ${if (pre == 0) "عند دخول الوقت فقط" else "${Arabic.digits(pre)} دقيقة"}", style = MaterialTheme.typography.titleMedium)
            Slider(pre.toFloat(), { pre = it.roundToInt() }, valueRange = 0f..30f, steps = 5)
            OrnamentDivider()
            Text("ضبط يدوي بالدقائق", style = MaterialTheme.typography.titleMedium)
            Prayer.values().forEach { pr ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pr.label, Modifier.weight(1f))
                    IconButton(onClick = { offsets[pr.key] = (offsets[pr.key] ?: 0) - 1 }) { Icon(Icons.Filled.Remove, "-") }
                    Text(Arabic.digits(offsets[pr.key] ?: 0), Modifier.width(36.dp), textAlign = TextAlign.Center)
                    IconButton(onClick = { offsets[pr.key] = (offsets[pr.key] ?: 0) + 1 }) { Icon(Icons.Filled.Add, "+") }
                }
            }
        }
    }
}

@Composable
fun PrayerMonthScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    var ym by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val days = remember(ym, app.tick) { PrayerRepo.month(ctx, ym.year, ym.monthValue) }
    ZadScaffold(com.zad.muslim.util.tr("الجدول الشهري", "Monthly timetable"), nav) { pad ->
        Column(Modifier.padding(pad)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ym = ym.minusMonths(1) }) { Icon(Icons.Filled.ChevronRight, "السابق") }
                Text("${Hijri.gregMonths[ym.monthValue - 1]} ${(ym.year).toString()}", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { ym = ym.plusMonths(1) }) { Icon(Icons.Filled.ChevronLeft, "التالي") }
            }
            val cols = listOf(tr("اليوم", "Day")) + Prayer.values().map { it.label }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { cols.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.secondary) } }
            LazyColumn {
                items(days) { d ->
                    val isToday = d.date == LocalDate.now()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Text((d.date.dayOfMonth).toString(), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        Prayer.values().forEach { pr -> Text(fmtTime(d[pr]), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .2f))
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun requestLocation(ctx: Context, onResult: (Location?) -> Unit) {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) { onResult(last); return }
    val provider = providers.firstOrNull() ?: run { onResult(last); return }
    if (Build.VERSION.SDK_INT >= 30) {
        lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(ctx)) { onResult(it ?: last) }
    } else {
        @Suppress("DEPRECATION")
        lm.requestSingleUpdate(provider, { onResult(it) }, android.os.Looper.getMainLooper())
    }
}

@Composable
fun LocationScreen(nav: Nav) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val p = app.prefs
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var manualLat by remember { mutableStateOf("") }
    var manualLng by remember { mutableStateOf("") }

    fun apply(name: String, lat: Double, lng: Double, tz: String, mode: String, method: String?) {
        p.locName = name; p.lat = lat; p.lng = lng; p.tzId = tz; p.locMode = mode
        if (method != null && !p.onboarded) p.calcMethod = method
        p.onboarded = true
        afterChange(ctx, app)
        status = "تم: $name"
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) {
            status = "جارٍ تحديد الموقع…"
            requestLocation(ctx) { loc ->
                if (loc == null) status = "تعذّر تحديد الموقع. فعّل GPS أو اختر مدينتك يدوياً."
                else {
                    val c = Cities.nearest(loc.latitude, loc.longitude)
                    val near = Cities.distanceKm(loc.latitude, loc.longitude, c.lat, c.lng) < 60
                    apply(if (near) "${c.name} (GPS)" else "موقعي الحالي", loc.latitude, loc.longitude, "", "gps", if (near) c.method else null)
                }
            }
        } else status = "لم تُمنح صلاحية الموقع. يمكنك اختيار المدينة يدوياً."
    }

    ZadScaffold(com.zad.muslim.util.tr("تحديد الموقع", "Location"), nav) { pad ->
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        // عند الكتابة في البحث: يُثبَّت حقل البحث أعلى الشاشة وتظهر النتائج تحته
        LaunchedEffect(query.isNotEmpty()) { if (query.isNotEmpty()) listState.scrollToItem(1) }
        LazyColumn(Modifier.padding(pad), state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            item {
                NoticeCard("يُستخدم الموقع على جهازك فقط لحساب المواقيت والقبلة، ولا يُرسل إلى أي جهة.")
                Spacer(Modifier.height(10.dp))
                Button(onClick = { perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.MyLocation, null); Spacer(Modifier.width(6.dp)); Text("استخدام GPS")
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp)) }
                var cityTz by remember { mutableStateOf(p.useCityTz) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("عرض المواقيت بتوقيت المدينة المختارة", style = MaterialTheme.typography.bodyMedium)
                        Text("اتركه مغلقاً إن كنت مقيماً في المدينة: تُعرض المواقيت بحسب ساعة هاتفك. فعّله فقط لمعرفة مواقيت مدينة أخرى بتوقيتها المحلي.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(cityTz, { cityTz = it; p.useCityTz = it; afterChange(ctx, app) })
                }
                OrnamentDivider()
                Text("إدخال الإحداثيات يدوياً", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(manualLat, { manualLat = it }, Modifier.weight(1f), label = { Text("خط العرض") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(manualLng, { manualLng = it }, Modifier.weight(1f), label = { Text("خط الطول") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                val la = manualLat.toDoubleOrNull(); val lo = manualLng.toDoubleOrNull()
                TextButton(enabled = la != null && lo != null && abs(la) <= 90 && abs(lo) <= 180, onClick = { apply("إحداثيات يدوية", la!!, lo!!, "", "manual", null) }) { Text("حفظ الإحداثيات (بتوقيت الجهاز)") }
                OrnamentDivider()
            }
            stickyHeader {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp)) {
                    Text("اختيار المدينة", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("ابحث باسم المدينة أو الدولة أو المقاطعة") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "مسح") } })
                }
            }
            val nq = Arabic.normalize(query)
            items(Cities.all.filter { nq.isEmpty() || Arabic.normalize(it.name + " " + it.country + " " + it.region).contains(nq) || it.region.contains(query.trim(), ignoreCase = true) }) { c ->
                ListRow(c.name, if (c.region.isBlank()) c.country else "${c.country} – ${c.region}", onClick = { apply(c.name, c.lat, c.lng, c.tz, "city", c.method); nav.back() })
            }
        }
    }
}

@Composable
fun QiblaScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = LocalApp.current.prefs
    if (!PrayerRepo.hasLocation(ctx)) { LocationScreen(nav); return }
    val qibla = remember { Qibla.bearing(p.lat, p.lng) }
    val decl = remember { GeomagneticField(p.lat.toFloat(), p.lng.toFloat(), 0f, System.currentTimeMillis()).declination }
    var azimuth by remember { mutableFloatStateOf(0f) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) }
    DisposableEffect(sensor) {
        val rot = FloatArray(9); val orient = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                SensorManager.getOrientation(rot, orient)
                val deg = ((Math.toDegrees(orient[0].toDouble()) + decl + 360) % 360).toFloat()
                azimuth = azimuth + (((deg - azimuth + 540) % 360) - 180) * 0.25f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) { accuracy = a }
        }
        sensor?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm.unregisterListener(l) }
    }
    val heading = ((azimuth % 360) + 360) % 360
    val diff = (((qibla - heading + 540) % 360) - 180).toFloat()
    val aligned = abs(diff) < 4
    val dialRot by animateFloatAsState(-heading, label = "dial")
    ZadScaffold(com.zad.muslim.util.tr("اتجاه القبلة", "Qibla direction"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(p.locName, style = MaterialTheme.typography.titleMedium)
            Text("القبلة: ${Arabic.digits("%.1f".format(qibla))}° من الشمال الجغرافي • المسافة إلى الكعبة ${Arabic.digits("%,d".format(Qibla.distanceKm(p.lat, p.lng).roundToInt()))} كم",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            if (sensor == null) NoticeCard("لا يحتوي هاتفك على مستشعر بوصلة. استخدم الدرجة أعلاه مع بوصلة خارجية: وجّه وجهك نحو ${Arabic.digits("%.0f".format(qibla))}° من الشمال.")
            else {
                val primary = MaterialTheme.colorScheme.primary
                val outline = MaterialTheme.colorScheme.outline
                val onBg = MaterialTheme.colorScheme.onBackground
                Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().rotate(dialRot)) {
                        val r = size.minDimension / 2
                        drawCircle(outline.copy(alpha = .5f), r, style = Stroke(3.dp.toPx()))
                        for (i in 0 until 72) rotate(i * 5f) {
                            val len = if (i % 18 == 0) 18.dp.toPx() else if (i % 2 == 0) 9.dp.toPx() else 5.dp.toPx()
                            drawLine(if (i == 0) androidx.compose.ui.graphics.Color(0xFFC0392B) else onBg.copy(alpha = .6f), Offset(center.x, center.y - r + 4), Offset(center.x, center.y - r + 4 + len), strokeWidth = 2.dp.toPx())
                        }
                        // مؤشر القبلة على القرص
                        rotate(qibla.toFloat()) {
                            val path = Path().apply {
                                moveTo(center.x, center.y - r + 28.dp.toPx()); lineTo(center.x - 14.dp.toPx(), center.y); lineTo(center.x + 14.dp.toPx(), center.y); close()
                            }
                            drawPath(path, if (aligned) Gold else primary)
                            drawRect(Green900, Offset(center.x - 11.dp.toPx(), center.y - r + 6.dp.toPx()), androidx.compose.ui.geometry.Size(22.dp.toPx(), 18.dp.toPx()))
                            drawRect(Gold, Offset(center.x - 11.dp.toPx(), center.y - r + 11.dp.toPx()), androidx.compose.ui.geometry.Size(22.dp.toPx(), 3.dp.toPx()))
                        }
                        drawCircle(onBg, 6.dp.toPx())
                    }
                    // اتجاه الهاتف (أعلى الشاشة)
                    Canvas(Modifier.fillMaxSize()) {
                        drawLine(Gold, Offset(center.x, 0f), Offset(center.x, 26.dp.toPx()), strokeWidth = 4.dp.toPx())
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(if (aligned) "أنت متجه نحو القبلة ✓" else if (diff > 0) "استدر يميناً ${Arabic.digits(abs(diff).roundToInt())}°" else "استدر يساراً ${Arabic.digits(abs(diff).roundToInt())}°",
                    style = MaterialTheme.typography.headlineSmall, color = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground)
                Text("اتجاه الهاتف: ${Arabic.digits(heading.roundToInt())}°", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                if (accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) NoticeCard("دقة البوصلة منخفضة: حرّك الهاتف في الهواء على شكل الرقم 8 عدة مرات للمعايرة.")
            }
            Spacer(Modifier.height(12.dp))
            NoticeCard("تعتمد دقة البوصلة على مستشعرات هاتفك وعلى التداخل المغناطيسي من المعادن والأجهزة الكهربائية القريبة. أبعد الهاتف عنها، وأمسكه أفقياً، وعايره بحركة الرقم 8. يُحسب الاتجاه من الشمال الجغرافي بعد تصحيح الانحراف المغناطيسي.")
        }
    }
}

@Composable
fun CalendarScreen(nav: Nav) {
    val app = LocalApp.current
    val p = app.prefs
    var month by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var adj by remember { mutableIntStateOf(p.hijriAdjust) }
    val today = LocalDate.now()
    ZadScaffold(com.zad.muslim.util.tr("التقويم الهجري", "Hijri calendar"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(12.dp)) {
            val h = Hijri.of(today, adj)
            HeroCard {
                Text(h.format(), style = MaterialTheme.typography.headlineSmall, color = com.zad.muslim.ui.theme.Ivory)
                Text(Hijri.gregFormat(today), style = MaterialTheme.typography.bodySmall, color = com.zad.muslim.ui.theme.GoldSoft)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Filled.ChevronRight, "السابق") }
                val hs = Hijri.of(month, adj); val he = Hijri.of(month.plusMonths(1).minusDays(1), adj)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Hijri.gregMonths[month.monthValue - 1]} ${(month.year).toString()}", style = MaterialTheme.typography.titleMedium)
                    Text(if (hs.month == he.month) "${hs.monthName} ${(hs.year).toString()}" else "${hs.monthName} – ${he.monthName} ${(he.year).toString()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.ChevronLeft, "التالي") }
            }
            // شبكة الأيام (تبدأ بالسبت)
            val week = listOf("سبت", "أحد", "إثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")
            Row { week.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            val lead = (month.dayOfWeek.value + 1) % 7 // السبت = 0
            val cells = (0 until lead).map { null } + (0 until month.lengthOfMonth()).map { month.plusDays(it.toLong()) }
            val events = mutableListOf<Pair<LocalDate, List<String>>>()
            cells.chunked(7).forEach { row ->
                Row {
                    row.forEach { d ->
                        Box(Modifier.weight(1f).aspectRatio(0.9f).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (d != null) {
                                val hd = Hijri.of(d, adj)
                                val ev = Hijri.events(hd)
                                if (ev.isNotEmpty()) events += d to ev
                                val isToday = d == today
                                Surface(shape = RoundedCornerShape(10.dp), color = when {
                                    isToday -> MaterialTheme.colorScheme.primary
                                    ev.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }, modifier = Modifier.fillMaxSize()) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text((hd.day).toString(), style = MaterialTheme.typography.titleSmall, color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                        Text((d.dayOfMonth).toString(), style = MaterialTheme.typography.labelSmall, color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("المناسبات في هذا الشهر", style = MaterialTheme.typography.titleMedium)
            val grouped = events.groupBy({ it.second.joinToString("، ") }, { it.first })
            if (grouped.isEmpty()) Text("لا توجد مناسبات.", style = MaterialTheme.typography.bodySmall)
            grouped.forEach { (ev, ds) ->
                ListRow(ev, ds.joinToString("، ") { "${(it.dayOfMonth).toString()} ${Hijri.gregMonths[it.monthValue - 1]}" })
            }
            OrnamentDivider()
            Text("تعديل التاريخ الهجري لاختلاف رؤية الهلال: ${(adj).toString()} يوم", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-2, -1, 0, 1, 2).forEach { v -> FilterChip(adj == v, { adj = v; p.hijriAdjust = v; app.refresh() }, label = { Text((v).toString()) }) }
            }
            NoticeCard("الحساب وفق تقويم أم القرى. بداية الشهر الشرعية تكون بالرؤية، فاضبط الفرق وفق إعلان بلدك. تُعرض المناسبات المتفق عليها فقط.")
        }
    }
}

/** يظهر فقط إذا كان في الهاتف ما قد يؤخّر الأذان: إذن المنبّهات الدقيقة، أو تقييد البطارية. */
@Composable
private fun AdhanOnTimeCard() {
    val ctx = LocalContext.current
    var exact by remember { mutableStateOf(Alarms.canExact(ctx)) }
    var battery by remember { mutableStateOf(Alarms.batteryUnrestricted(ctx)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { exact = Alarms.canExact(ctx); battery = Alarms.batteryUnrestricted(ctx); Alarms.scheduleAll(ctx) }
        }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (exact && battery) return
    fun open(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text("ليصل الأذان في وقته تماماً", style = MaterialTheme.typography.titleSmall)
            Text("قد يؤخّر نظام الهاتف التنبيهات لتوفير البطارية. فعّل ما يلي:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
            if (!exact) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("١. السماح بالمنبّهات والتذكيرات", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { if (Build.VERSION.SDK_INT >= 31) open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + ctx.packageName))) }) { Text("فتح") }
            }
            if (!battery) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${if (exact) "١" else "٢"}. البطارية: «غير مقيّد»", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))) ||
                        open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }) { Text("فتح") }
            }
            if (!battery) Text("في سامسونج: معلومات التطبيق ← البطارية ← «غير مقيّد»، ولا تضع التطبيق ضمن «التطبيقات النائمة» أو «النوم العميق».",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}
