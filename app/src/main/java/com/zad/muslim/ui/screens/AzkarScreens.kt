@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui.screens

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.data.UserDb
import com.zad.muslim.data.Zikr
import com.zad.muslim.ui.*
import com.zad.muslim.util.Arabic

@Composable
fun AzkarGroupsScreen(nav: Nav) {
    val repo = LocalRepo.current
    val ctx = LocalContext.current
    val app = LocalApp.current
    val groups = remember { repo.zikrGroups() }
    val done = remember(app.tick) { UserDb.get(ctx).groupsDone() }
    ZadScaffold(com.zad.muslim.util.tr("الأذكار والأدعية", "Adhkar & duas"), nav, showBack = false, actions = {
        IconButton(onClick = { nav.go("tasbeeh") }) { Icon(Icons.Filled.TouchApp, "المسبحة") }
    }) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            item { NoticeCard("المصدر الرئيس: «حصن المسلم» للشيخ سعيد بن وهف القحطاني مع تخريج كل ذكر كما ورد في الكتاب، إضافة إلى أدعية من القرآن الكريم وصحيح البخاري.", Modifier.padding(16.dp)) }
            items(groups) { g ->
                ListRow(g.title, "${Arabic.digits(g.count)} ذكر",
                    leading = { NumberBadge(Arabic.digits(g.id)) },
                    trailing = { if (g.id in done) Icon(Icons.Filled.CheckCircle, "مكتمل اليوم", tint = MaterialTheme.colorScheme.primary) },
                    onClick = { nav.go("azkar/${g.id}") })
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun vibrate(ctx: android.content.Context, ms: Long) {
    val v = ctx.getSystemService(Vibrator::class.java) ?: return
    if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
}

@Composable
fun AzkarScreen(nav: Nav, groupId: Int) {
    val repo = LocalRepo.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    val user = remember { UserDb.get(ctx) }
    val group = remember { repo.zikrGroup(groupId) }
    val list = remember { repo.azkar(groupId) }
    val counts = remember { mutableStateMapOf<Int, Int>().apply { putAll(user.zikrCounts()) } }
    val completed = list.count { (counts[it.id] ?: 0) >= it.count }
    LaunchedEffect(completed) {
        user.setGroupDone(groupId, list.isNotEmpty() && completed == list.size)
        app.tick++
    }
    ZadScaffold(group?.title ?: "الأذكار", nav, actions = {
        IconButton(onClick = { user.resetGroup(list.map { it.id }); counts.clear() }) { Icon(Icons.Filled.Refresh, "إعادة ضبط") }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    LinearProgressIndicator(progress = { if (list.isEmpty()) 0f else completed.toFloat() / list.size }, Modifier.fillMaxWidth().height(8.dp))
                    Text("أتممت ${Arabic.digits(completed)} من ${Arabic.digits(list.size)} • تُعاد الأعداد تلقائياً كل يوم", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    group?.note?.let { Spacer(Modifier.height(8.dp)); NoticeCard(it) }
                }
            }
            items(list, key = { it.id }) { z ->
                ZikrCard(z, counts[z.id] ?: 0) { c ->
                    counts[z.id] = c; user.setZikrCount(z.id, c)
                    if (app.prefs.vibrate) vibrate(ctx, if (c >= z.count) 60 else 15)
                }
            }
        }
    }
}

@Composable
fun ZikrCard(z: Zikr, count: Int, onCount: (Int) -> Unit) {
    var showRef by remember { mutableStateOf(false) }
    val done = count >= z.count
    val bg by animateColorAsState(if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, label = "bg")
    Card(
        onClick = { if (!done) onCount(count + 1) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (z.subtitle.isNotBlank()) Text(Arabic.stripTashkeel(z.subtitle), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            if (z.kind == "quran") Text(z.text, style = androidx.compose.ui.text.TextStyle(fontFamily = com.zad.muslim.ui.theme.QuranFont,
                fontSize = com.zad.muslim.ui.theme.LocalZadText.current.quranSize.sp, lineHeight = (com.zad.muslim.ui.theme.LocalZadText.current.quranSize * 2).sp))
            else Text(z.text, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer) {
                    Text(if (done) "✓ تم" else "${Arabic.digits(count)} / ${Arabic.digits(z.count)}",
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp), fontWeight = FontWeight.Bold,
                        color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onCount(0) }) { Icon(Icons.Filled.Replay, "إعادة العداد", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = { showRef = !showRef }) { Icon(if (showRef) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, "المصدر") }
                FavButton("zikr", "${z.id}", z.text.take(60))
                ShareCopyButtons("${z.text}\n\n[${z.reference}]")
            }
            if (showRef) SourceLine(z.reference + if (z.kind == "hisn") "\n(التخريج كما في حصن المسلم)" else "")
        }
    }
}

@Composable
fun ZikrSingleScreen(nav: Nav, id: Int) {
    val repo = LocalRepo.current
    val z = remember { repo.zikr(id) }
    var c by remember { mutableIntStateOf(0) }
    ZadScaffold(com.zad.muslim.util.tr("ذكر", "Dhikr"), nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            if (z == null) EmptyState("غير موجود") else {
                ZikrCard(z, c) { c = it }
                TextButton(onClick = { nav.go("azkar/${z.groupId}") }, modifier = Modifier.padding(16.dp)) { Text("فتح القسم كاملاً") }
            }
        }
    }
}
