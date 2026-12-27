package com.zad.muslim.ui.screens

import com.zad.muslim.util.time
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zad.muslim.data.Prefs
import com.zad.muslim.notify.SilentMode
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.TimeFmt
import com.zad.muslim.util.tr

/** قسم «الوضع الصامت وقت الصلاة» في الإعدادات: متوقف افتراضياً، ويبيّن للمستخدم متى يبدأ ومتى يعود الصوت. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SilentSettingsSection(p: com.zad.muslim.data.ZadPrefs, reschedule: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(p.silentOn) }
    var mode by remember { mutableStateOf(p.silentMode) }
    var delay by remember { mutableIntStateOf(p.silentDelay) }
    var dur by remember { mutableIntStateOf(p.silentMin) }
    var jum by remember { mutableIntStateOf(p.silentJumuahMin) }
    var prayers by remember { mutableStateOf(p.silentPrayers) }
    var dnd by remember { mutableStateOf(SilentMode.hasDndAccess(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    // بعد الرجوع من شاشة إذن «عدم الإزعاج» نحدّث الحالة
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { dnd = SilentMode.hasDndAccess(ctx); tick++ } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    fun apply() { reschedule(); tick++ }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("تفعيل", "Enable"), style = MaterialTheme.typography.bodyMedium)
            Text(tr("يحوّل الهاتف إلى الاهتزاز بعد الأذان ثم يعيد الصوت تلقائياً", "Switches to vibrate after the Adhan, then restores sound"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, { on = it; p.silentOn = it; apply() })
    }
    if (!on) return

    Text(tr("الوضع", "Mode"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(mode == "vibrate", { mode = "vibrate"; p.silentMode = "vibrate"; apply() }, label = { Text(tr("اهتزاز", "Vibrate")) })
        FilterChip(mode == "silent", { mode = "silent"; p.silentMode = "silent"; apply() }, label = { Text(tr("صامت تماماً", "Fully silent")) })
    }
    if (!dnd) {
        val failed = SilentMode.lastFailed(ctx)
        Text(
            when {
                failed -> tr("لم يتمكن التطبيق من إسكات هاتفك في المرة الماضية: هاتفك يتطلب إذن «عدم الإزعاج».", "Last time the phone could not be silenced: this phone requires Do Not Disturb access.")
                mode == "silent" -> tr("الصامت التام يحتاج إذن «عدم الإزعاج». إلى أن تمنحه سيُستخدم الاهتزاز.", "Full silence needs Do Not Disturb access; until granted, vibrate is used.")
                else -> tr("مهم: على سامسونج وبعض الهواتف لا يعمل التحويل التلقائي إلا بإذن «عدم الإزعاج»، حتى للاهتزاز.", "On Samsung and some phones this only works with Do Not Disturb access, even for vibrate.")
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) {
            Text(tr("منح إذن «عدم الإزعاج» ←", "Grant Do Not Disturb access ←"))
        }
    }

    Text(if (delay == 0) tr("يبدأ: مع الأذان", "Starts: at the Adhan") else tr("يبدأ بعد الأذان بـ ${Arabic.digits(delay)} دقائق", "Starts $delay min after the Adhan"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0, 5, 10, 15, 20).forEach { m -> FilterChip(delay == m, { delay = m; p.silentDelay = m; apply() }, label = { Text(if (m == 0) tr("مع الأذان", "At Adhan") else Arabic.digits(m)) }) }
    }
    Text(tr("يبقى صامتاً لمدة: ${Arabic.digits(dur)} دقيقة", "Stays silent for: $dur min"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(15, 20, 30, 45, 60).forEach { m -> FilterChip(dur == m, { dur = m; p.silentMin = m; apply() }, label = { Text(Arabic.digits(m)) }) }
    }
    Text(tr("صلاة الجمعة: يبدأ مع الأذان ويبقى ${Arabic.digits(jum)} دقيقة", "Friday prayer: starts at the Adhan, lasts $jum min"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(45, 60, 75, 90).forEach { m -> FilterChip(jum == m, { jum = m; p.silentJumuahMin = m; apply() }, label = { Text(Arabic.digits(m)) }) }
    }
    Text(tr("الصلوات", "Prayers"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SilentMode.PRAYERS.forEach { pr ->
            val sel = pr.key in prayers
            FilterChip(sel, {
                prayers = if (sel) prayers - pr.key else prayers + pr.key; p.silentPrayers = prayers; apply()
            }, label = { Text(pr.label) })
        }
    }

    // ما سيحدث فعلاً في الصلاة القادمة، بالأوقات
    val next = remember(tick, delay, dur, jum, prayers, mode, dnd) { runCatching { SilentMode.nextWindow(ctx, p) }.getOrNull() }
    val how = if (mode == "silent" && dnd) tr("صامتاً", "silent") else tr("على الاهتزاز", "on vibrate")
    Card(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DoNotDisturbOn, null); Spacer(Modifier.width(10.dp))
            Text(
                when {
                    prayers.isEmpty() -> tr("اختر صلاة واحدة على الأقل.", "Pick at least one prayer.")
                    next == null -> tr("حدّد موقعك أولاً لحساب أوقات الصلاة.", "Set your location first.")
                    else -> tr("في صلاة ${next.first.ar} القادمة: سيكون الهاتف $how من الساعة ${TimeFmt.time(next.second)} حتى ${TimeFmt.time(next.third)}، ثم يعود الصوت تلقائياً.",
                        "Next ${next.first.en}: the phone will be $how from ${TimeFmt.time(next.second)} to ${TimeFmt.time(next.third)}, then sound returns.")
                }, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Text(tr("إن كان الهاتف صامتاً أصلاً لا يغيّر التطبيق شيئاً، وإن أعدت الصوت بنفسك أثناء المدة لا يعيده للصامت. ويظهر إشعار فيه زر «إعادة الصوت الآن».",
        "If the phone is already silent nothing changes; if you restore sound yourself it stays on. A notification offers “Restore sound now”."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}
