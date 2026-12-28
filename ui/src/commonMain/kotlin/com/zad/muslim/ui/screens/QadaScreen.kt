package com.zad.muslim.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zad.muslim.ui.*
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import com.zad.muslim.util.Qada
import com.zad.muslim.util.tr
import com.zad.muslim.time.LocalDate

private val PRAYERS = listOf("الفجر" to "Fajr", "الظهر" to "Dhuhr", "العصر" to "Asr", "المغرب" to "Maghrib", "العشاء" to "Isha")

/** حاسبة الصلوات الفائتة ومتابعة قضائها (حساب عددي فقط). */
@Composable
fun QadaScreen(nav: Nav) {
    val prefs = LocalApp.current.prefs
    var left by remember { mutableStateOf(prefs.qadaLeft) }
    var total by remember { mutableIntStateOf(prefs.qadaTotal) }
    var editing by rememberSaveable { mutableStateOf(prefs.qadaTotal == 0) }
    var confirmReset by remember { mutableStateOf(false) }
    fun save(v: List<Int>) { left = v; prefs.qadaLeft = v }

    if (confirmReset) AlertDialog(onDismissRequest = { confirmReset = false },
        title = { Text(tr("حساب جديد؟", "Start over?")) },
        text = { Text(tr("سيُحذف ما سجّلته من القضاء وتبدأ حساباً جديداً.", "Your recorded progress will be cleared.")) },
        confirmButton = { TextButton(onClick = { confirmReset = false; editing = true }) { Text(tr("نعم", "Yes")) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(tr("إلغاء", "Cancel")) } })

    ZadScaffold(tr("قضاء الصلوات الفائتة", "Missed prayers"), nav) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (editing) Calculator(onStart = { days ->
                val v = List(5) { days }
                save(v); total = days * 5; prefs.qadaTotal = total; editing = false
            }, onCancel = if (total > 0) ({ editing = false }) else null)
            else Tracker(left, total, prefs.qadaPerDay, onChange = ::save, onPerDay = { prefs.qadaPerDay = it }, onReset = { confirmReset = true })
            // فتاوى أهل العلم في المسألة بنصها، منقولة من المحتوى الموثّق (تُفتح عند الضغط)
            QadaFatwas()
            Text(tr("الحساب تقريبي بعدد الأيام. وللحكم الفقهي في قضاء الفوائت يُرجع إلى أهل العلم.", "This is an approximate day count. For the ruling on making up prayers, consult scholars."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NumField(label: String, value: String, tag: String, modifier: Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(value, { v -> onChange(v.filter { it.isDigit() || it in '٠'..'٩' }.take(4)) }, modifier.testTag(tag), label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(12.dp))

private fun num(s: String): Int = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("").toIntOrNull() ?: 0

@Composable
private fun Calculator(onStart: (Int) -> Unit, onCancel: (() -> Unit)?) {
    var years by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("") }
    var hijri by rememberSaveable { mutableStateOf(true) }
    var excl by rememberSaveable { mutableStateOf("") }
    var showExcl by rememberSaveable { mutableStateOf(false) }
    val r = Qada.compute(num(years), num(months), num(days), hijri, if (showExcl) num(excl) else 0)

    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("كم المدة التي فاتتك فيها الصلاة؟", "How long were prayers missed?"), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(tr("سنوات", "Years"), years, "qada_years", Modifier.weight(1f)) { years = it }
                NumField(tr("أشهر", "Months"), months, "qada_months", Modifier.weight(1f)) { months = it }
                NumField(tr("أيام", "Days"), days, "qada_days", Modifier.weight(1f)) { days = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(hijri, { hijri = true }, label = { Text(tr("سنوات هجرية", "Hijri years")) })
                FilterChip(!hijri, { hijri = false }, label = { Text(tr("سنوات ميلادية", "Gregorian years")) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(showExcl, { showExcl = it })
                Text(tr("للمرأة: طرح أيام الحيض من كل شهر", "For women: subtract menstruation days per month"), Modifier.weight(1f))
            }
            if (showExcl) NumField(tr("عدد الأيام في الشهر تقريباً", "Days per month (approx.)"), excl, "qada_excl", Modifier.fillMaxWidth()) { excl = it }
            HorizontalDivider()
            Text(tr("النتيجة", "Result"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            ResultLine(tr("عدد الأيام", "Days"), r.net)
            if (r.excluded > 0) ResultLine(tr("بعد طرح", "After subtracting"), r.excluded, tr("من الأيام", "days"))
            ResultLine(tr("مجموع الصلوات", "Total prayers"), r.prayers, bold = true)
            Text(tr("أي ${Arabic.digits(r.net)} صلاة من كل صلاة من الصلوات الخمس.", "That is ${r.net} of each of the five prayers."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { onStart(r.net) }, enabled = r.net > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("qada_start")) {
                Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(tr("ابدأ متابعة القضاء", "Start tracking"))
            }
            if (onCancel != null) TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(tr("رجوع إلى المتابعة", "Back to tracking")) }
        }
    }
}

@Composable
private fun ResultLine(label: String, value: Int, unit: String? = null, bold: Boolean = false) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Text(Arabic.digits(value) + (unit?.let { " $it" } ?: ""), style = if (bold) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
        fontWeight = if (bold) FontWeight.Bold else null, color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Tracker(left: List<Int>, total: Int, perDay0: Int, onChange: (List<Int>) -> Unit, onPerDay: (Int) -> Unit, onReset: () -> Unit) {
    val remaining = left.sum()
    val done = (total - remaining).coerceAtLeast(0)
    var perDay by remember { mutableIntStateOf(perDay0.coerceIn(1, 10)) }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("المتبقي", "Remaining"), style = MaterialTheme.typography.labelLarge)
            Text(Arabic.digits(remaining), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("qada_remaining"))
            Text(tr("صلاة من أصل ${Arabic.digits(total)}", "prayers of $total"), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, Modifier.fillMaxWidth().padding(top = 10.dp).height(10.dp), trackColor = MaterialTheme.colorScheme.surface)
            Text(tr("قضيت ${Arabic.digits(done)} صلاة", "$done made up"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
    Button(onClick = { onChange(left.map { (it - 1).coerceAtLeast(0) }) }, enabled = remaining > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("qada_day")) {
        Icon(Icons.Filled.CheckCircle, null); Spacer(Modifier.width(6.dp)); Text(tr("قضيت يوماً كاملاً (خمس صلوات)", "Made up a full day (5 prayers)"))
    }
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(vertical = 6.dp)) {
            PRAYERS.forEachIndexed { i, (ar, en) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(ar, en), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { onChange(left.toMutableList().also { it[i] = it[i] + 1 }) }) { Icon(Icons.Filled.Add, tr("تراجع", "Undo")) }
                    Text(Arabic.digits(left[i]), style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(min = 56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    FilledTonalIconButton(onClick = { onChange(left.toMutableList().also { it[i] = (it[i] - 1).coerceAtLeast(0) }) }, enabled = left[i] > 0) {
                        Icon(Icons.Filled.Remove, tr("قضيت واحدة", "Made up one"))
                    }
                }
                if (i < PRAYERS.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            }
        }
    }
    Text(tr("اضغط − بعد كل صلاة تقضيها، و+ للتراجع.", "Tap − after each prayer you make up, + to undo."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(tr("خطة الإنهاء", "Finish plan"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(tr("إذا قضيت كل يوم صلوات ${daysAr(perDay)} فائتة (${Arabic.digits(perDay * 5)} صلاة):",
                "If you make up $perDay day(s) every day (${perDay * 5} prayers):"), style = MaterialTheme.typography.bodyMedium)
            Slider(perDay.toFloat(), { perDay = it.toInt(); onPerDay(perDay) }, valueRange = 1f..10f, steps = 8, colors = SliderDefaults.colors(thumbColor = Gold))
            val n = Qada.daysToFinish(remaining, perDay)
            val end = LocalDate.now().plusDays(n.toLong())
            Text(if (n == 0) tr("أتممت القضاء.", "All made up.") else tr("تنتهي بعد ${daysAr(n)} تقريباً، في ${Hijri.gregFormat(end)}", "You'd finish in about $n days, on $end"),
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        }
    }
    OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(6.dp)); Text(tr("حساب جديد", "New calculation")) }
}

private fun daysAr(n: Int): String = when {
    n == 1 -> "يوم واحد"
    n == 2 -> "يومين"
    n in 3..10 -> "${Arabic.digits(n)} أيام"
    else -> "${Arabic.digits(n)} يوماً"
}

@Composable
private fun QadaFatwas() {
    val repo = LocalRepo.current
    val items = remember { repo.topicsByTitle(listOf("قضاء الصلوات الفائتة")).firstOrNull()?.let { repo.topicItems(it.id) }.orEmpty() }
    if (items.isEmpty()) return
    Text(tr("فتاوى أهل العلم في المسألة", "Scholars' fatwas on this"), style = MaterialTheme.typography.titleSmall)
    items.forEach { f ->
        var open by rememberSaveable(f.id) { mutableStateOf(false) }
        Card(onClick = { open = !open }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.ref.substringBefore("، ج").substringBefore(" ("), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                }
                Text(if (open) f.text else f.text.lineSequence().first(), style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                if (open) {
                    SourceLine(f.ref)
                    Row { ShareCopyButtons("${f.text}\n\n[${f.ref}]") }
                } else Text(tr("اضغط لقراءة الفتوى كاملة", "Tap to read the full fatwa"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
