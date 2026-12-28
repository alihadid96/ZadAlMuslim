package com.zad.muslim.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zad.muslim.notify.Alarms

/** يظهر فقط إذا كان في الهاتف ما قد يؤخّر الأذان: إذن المنبّهات الدقيقة، أو تقييد البطارية. */
@Composable
fun AdhanOnTimeCard() {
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
