package com.zad.muslim.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.zad.muslim.R
import com.zad.muslim.util.Arabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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

object ShareImage {
    private const val W = 1080
    private const val H = 1350
    private const val GREEN = 0xFF0E3B2E.toInt()
    private const val GOLD = 0xFFC9A24B.toInt()
    private const val GOLD_LIGHT = 0xFFE8CD86.toInt()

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

    private fun clean(s: String) = s.replace("‏", "").replace("‎", "").replace(Regex("\\s+"), " ").trim()

    fun render(ctx: Context, card: ShareCard): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(GREEN)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = GOLD; strokeWidth = 4f }
        c.drawRoundRect(RectF(36f, 36f, W - 36f, H - 36f), 8f, 8f, stroke)
        stroke.strokeWidth = 1.5f; stroke.alpha = 140
        c.drawRoundRect(RectF(50f, 50f, W - 50f, H - 50f), 6f, 6f, stroke)

        val cairo = ResourcesCompat.getFont(ctx, R.font.cairo_regular) ?: Typeface.DEFAULT
        val cairoBold = ResourcesCompat.getFont(ctx, R.font.cairo_bold) ?: Typeface.DEFAULT_BOLD
        val bodyFace = ResourcesCompat.getFont(ctx, if (card.quran) R.font.hafs else R.font.naskh_regular) ?: Typeface.DEFAULT

        // العنوان
        val head = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = cairo; color = GOLD; textSize = 34f; textAlign = Paint.Align.CENTER }
        c.drawText("◆  ${card.label}  ◆", W / 2f, 140f, head)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD; strokeWidth = 2f; alpha = 160 }
        c.drawLine(W / 2f - 250f, 128f, W / 2f - 120f, 128f, line); c.drawLine(W / 2f + 120f, 128f, W / 2f + 250f, 128f, line)

        // النص: يصغر الخط حتى يتسع، وإن طال جداً يُختصر بعلامة «…»
        val top = 200f; val bottomLimit = 1060f; val boxW = W - 2 * 110
        val avail = bottomLimit - top - (if (card.grade != null) 180f else 130f)  // مساحة للمرجع والحكم تحت النص
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = bodyFace; color = android.graphics.Color.WHITE }
        var body = clean(card.body)
        fun layout(text: String, size: Float): StaticLayout {
            tp.textSize = size
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, boxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, if (card.quran) 1.55f else 1.35f).setIncludePad(true).build()
        }
        var size = if (card.quran) 64f else 54f
        val min = if (card.quran) 34f else 30f
        var lay = layout(body, size)
        while (lay.height > avail && size > min) { size -= 2f; lay = layout(body, size) }
        if (lay.height > avail) {
            var lo = 0; var hi = body.length
            while (lo < hi) { val mid = (lo + hi + 1) / 2; if (layout(body.take(mid) + " …", size).height <= avail) lo = mid else hi = mid - 1 }
            val cut = body.take(lo).let { s -> s.substring(0, s.lastIndexOf(' ').takeIf { it > lo / 2 } ?: s.length) }
            body = "$cut …"; lay = layout(body, size)
        }
        // المرجع تحت النص مباشرة (يلتف على سطرين إن طال)، والكتلة كلها في وسط المساحة
        val refP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = cairo; color = GOLD_LIGHT; textSize = 34f }
        val refText = card.ref.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")
        val refLay = StaticLayout.Builder.obtain(refText, 0, refText.length, refP, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL).setMaxLines(3).build()
        val gradeP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = cairo; color = 0xFFCFE8D6.toInt(); textSize = 30f }
        val gradeLay = card.grade?.let { g -> StaticLayout.Builder.obtain(g, 0, g.length, gradeP, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL).setMaxLines(2).build() }
        val blockH = lay.height + 30f + refLay.height + (gradeLay?.let { it.height + 12f } ?: 0f)
        val y0 = top + ((bottomLimit + 70f - top) - blockH) / 2f
        c.save(); c.translate(110f, y0); lay.draw(c); c.restore()
        c.save(); c.translate(110f, y0 + lay.height + 30f); refLay.draw(c); c.restore()
        gradeLay?.let { c.save(); c.translate(110f, y0 + lay.height + 30f + refLay.height + 12f); it.draw(c); c.restore() }

        // التذييل: اسم التطبيق
        val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = cairoBold; color = GOLD_LIGHT; textSize = 44f; textAlign = Paint.Align.CENTER }
        c.drawText("منهل المسلم", W / 2f, H - 150f, foot)
        foot.typeface = cairo; foot.textSize = 28f; foot.color = 0xFFCFD8D3.toInt()
        c.drawText("قرآن وحديث وأذان – يعمل دون إنترنت", W / 2f, H - 100f, foot)
        return bmp
    }

    fun shareBitmap(ctx: Context, bmp: Bitmap, caption: String) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "manhal-share.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, caption)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** نافذة المشاركة: معاينة الصورة، ثم «مشاركة كصورة» أو «مشاركة كنص» أو «نسخ النص». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(card: ShareCard, onDismiss: () -> Unit, controls: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, card) {
        value = if (card.imageBlocked != null) null else withContext(Dispatchers.Default) { runCatching { ShareImage.render(ctx, card) }.getOrNull() }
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
            } else Box(Modifier.height(300.dp).aspectRatio(1080f / 1350f).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), "معاينة الصورة", Modifier.fillMaxSize()) else CircularProgressIndicator()
            }
            controls?.let { Spacer(Modifier.height(10.dp)); it() }
            Spacer(Modifier.height(14.dp))
            if (card.imageBlocked == null) Button(onClick = { bmp?.let { ShareImage.shareBitmap(ctx, it, "— من تطبيق منهل المسلم") }; onDismiss() }, enabled = bmp != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share_image")) {
                Icon(Icons.Filled.Image, null); Spacer(Modifier.width(8.dp)); Text("مشاركة كصورة")
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { Share.text(ctx, card.plain); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("مشاركة كنص")
                }
                OutlinedButton(onClick = { Share.copy(ctx, card.plain); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("نسخ النص")
                }
            }
        }
    }
}

/** زر المشاركة الموحّد: يفتح نافذة المشاركة (صورة أو نص أو نسخ). */
@Composable
fun ShareCardButton(card: () -> ShareCard) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf<ShareCard?>(null) }
    IconButton(onClick = { Share.copy(ctx, card().plain) }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    IconButton(onClick = { show = card() }) { Icon(Icons.Filled.Share, "مشاركة", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    show?.let { ShareSheet(it, onDismiss = { show = null }) }
}
