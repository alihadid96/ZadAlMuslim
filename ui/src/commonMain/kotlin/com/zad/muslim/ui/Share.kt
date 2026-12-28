package com.zad.muslim.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zad.muslim.util.Arabic

/**
 * بطاقة مشاركة: النص كما هو في التطبيق مع مرجعه.
 * [quran] = يُرسم بخط مصحف المدينة؛ وإلا بخط النسخ.
 * [plain] = النص الذي يُنسخ أو يُرسل كتابة.
 */
data class ShareCard(
    val label: String, val body: String, val ref: String, val quran: Boolean, val plain: String,
    /** حكم الحديث كما يُكتب على الصورة (مثل «الحكم: صحيح – الألباني»). */
    val grade: String? = null,
    /** إن لم يكن null: لا يُشارك كصورة، ويُعرض هذا السبب (مثل الحديث الضعيف). */
    val imageBlocked: String? = null,
)

/** نافذة المشاركة: معاينة الصورة، ثم «مشاركة كصورة» أو «مشاركة كنص» أو «نسخ النص». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(card: ShareCard, onDismiss: () -> Unit, controls: (@Composable () -> Unit)? = null) {
    val platform = LocalPlatform.current
    // صورة المشاركة تُرسم خارج خيط الواجهة (أندرويد: Canvas كما كان)
    val showImage = card.imageBlocked == null && platform.canShareImage
    val bmp by produceState<ImageBitmap?>(null, card) {
        value = if (!showImage) null else runCatching { platform.renderShareCard(card) }.getOrNull()
    }
    // تُفتح كاملة حتى تظهر الأزرار مباشرة، والمعاينة بارتفاع ثابت يناسب الشاشات الصغيرة
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("مشاركة", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            if (card.imageBlocked != null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        card.grade?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                        Text(card.imageBlocked, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            } else if (showImage) Box(Modifier.height(300.dp).aspectRatio(1080f / 1350f).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                val b = bmp
                if (b != null) Image(b, "معاينة الصورة", Modifier.fillMaxSize()) else CircularProgressIndicator()
            }
            controls?.let { Spacer(Modifier.height(10.dp)); it() }
            Spacer(Modifier.height(14.dp))
            if (showImage) Button(onClick = { bmp?.let { platform.shareImage(it) }; onDismiss() }, enabled = bmp != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share_image")) {
                Icon(Icons.Filled.Image, null); Spacer(Modifier.width(8.dp)); Text("مشاركة كصورة")
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { platform.shareText(card.plain); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("مشاركة كنص")
                }
                OutlinedButton(onClick = { platform.copyText(card.plain); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("نسخ النص")
                }
            }
        }
    }
}

/** زر المشاركة الموحّد: يفتح نافذة المشاركة (صورة أو نص أو نسخ). */
@Composable
fun ShareCardButton(card: () -> ShareCard) {
    val platform = LocalPlatform.current
    var show by remember { mutableStateOf<ShareCard?>(null) }
    IconButton(onClick = { platform.copyText(card().plain) }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    IconButton(onClick = { show = card() }) { Icon(Icons.Filled.Share, "مشاركة", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    show?.let { ShareSheet(it, onDismiss = { show = null }) }
}

/** نص المشاركة: متن الحديث من الصحابي. */
object ShareText {
    /** يبدأ نص الحديث من الصحابي إن كان المتن بين علامتي تنصيص (يُحذف السند فقط، والباقي كما هو). */
    private inline fun String.indexOfFirst(from: Int, pred: (Char) -> Boolean): Int {
        for (i in from until length) if (pred(this[i])) return i
        return -1
    }

    fun fromCompanion(text: String): String {
        val q = text.indexOfFirst { it == '"' || it == '«' }
        if (q <= 0) return text
        val head = text.substring(0, q)
        val plainHead = Arabic.stripTashkeel(head)
        // آخر «عن» قبل المتن (بعد إزالة التشكيل تبقى المواضع نفسها تقريباً، فنبحث في النص الأصلي بنمط يتجاوز الحركات)
        val re = Regex("(^|[\\s،,])ع[\\u064B-\\u0652]*ن[\\u064B-\\u0652]*\\s")
        val m = re.findAll(head).lastOrNull() ?: return text
        if (!plainHead.contains("عن")) return text
        val start = m.range.first + (if (m.groupValues[1].isEmpty()) 0 else 1)
        // ينتهي عند علامة التنصيص التي تغلق المتن (ما بعدها غالباً إسناد آخر)
        // نقطع فقط إن كان في النص زوج واحد من علامات التنصيص، حتى لا يُقطع متن فيه اقتباس داخلي
        val quotes = text.count { it == '"' || it == '«' || it == '»' }
        val close = text.indexOfFirst(q + 1) { it == '"' || it == '»' }
        val end = if (quotes == 2 && close > q) close + 1 else text.length
        return text.substring(start, end).trim()
    }
}

/** بطاقة مشاركة حديث من المكتبة: الحكم على الصورة وفي النص، ولا يُنشر الضعيف والموضوع كصورة. */
fun hadithCard(body: String, fullText: String, ref: String, summary: String, grades: List<com.zad.muslim.data.LibGrade>, sahihain: Boolean): ShareCard {
    val g = grades.firstOrNull { it.grader.contains("Albani", true) } ?: grades.firstOrNull()
    val label = g?.let { (it.ar ?: it.raw) + " – " + it.graderAr.substringBefore(" بن ").let { n -> if (n.contains("الألباني")) "الألباني" else it.graderAr } }
    val grade = when {
        sahihain || summary == "sahihain" -> "الحكم: صحيح"
        label != null -> "الحكم: $label"
        else -> "لم يُذكر حكمه في المصدر"
    }
    val blocked = when (summary) {
        "daif", "daif_jiddan" -> "لا يُنشر كصورة لأن حكمه ضعيف. يمكنك نسخ النص مع حكمه."
        "mawdu" -> "لا يُنشر كصورة لأنه موضوع (مكذوب). يمكنك نسخ النص مع حكمه للتنبيه عليه."
        "none" -> if (sahihain) null else "لا يُنشر كصورة لأن حكمه غير مذكور في المصدر."
        else -> null
    }
    return ShareCard("حديث", body, ref, quran = false, plain = "$fullText\n\n[$ref]\n$grade", grade = grade, imageBlocked = blocked)
}

