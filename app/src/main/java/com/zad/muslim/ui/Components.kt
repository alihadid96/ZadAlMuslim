@file:OptIn(ExperimentalMaterial3Api::class)

package com.zad.muslim.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.Green700
import com.zad.muslim.ui.theme.Green900

@Composable
fun ZadScaffold(
    title: String,
    nav: Nav,
    showBack: Boolean = true,
    brand: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    if (brand) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(androidx.compose.ui.res.painterResource(com.zad.muslim.R.drawable.ic_logo), null, Modifier.size(28.dp), tint = Gold)
                        Spacer(Modifier.width(8.dp))
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = { if (showBack) IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع") } },
                actions = actions,
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = floating,
        containerColor = MaterialTheme.colorScheme.background,
        // عند ظهور لوحة المفاتيح تتقلص المساحة فيبقى المحتوى قابلاً للتمرير ولا يختفي حقل الكتابة خلفها
        modifier = Modifier.imePadding(),
        content = content,
    )
}

/** نجمة ثمانية (ربع الحزب) زخرفية بسيطة. */
@Composable
fun StarOrnament(size: Dp = 18.dp, color: Color = Gold) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val inset = s * 0.18f
        for (r in listOf(0f, 45f)) rotate(r) {
            drawRect(color, topLeft = Offset(inset, inset), size = androidx.compose.ui.geometry.Size(s - 2 * inset, s - 2 * inset), style = Stroke(width = s * 0.08f))
        }
        drawCircle(color, radius = s * 0.07f)
    }
}

@Composable
fun OrnamentDivider(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Gold.copy(alpha = 0.35f))
        Spacer(Modifier.width(8.dp)); StarOrnament(14.dp); Spacer(Modifier.width(8.dp))
        HorizontalDivider(Modifier.weight(1f), color = Gold.copy(alpha = 0.35f))
    }
}

@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Green900, Green700)))
            .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
    ) {
        // زخرفة خلفية خفيفة
        Canvas(Modifier.matchParentSize()) {
            val step = 46.dp.toPx()
            var x = size.width - step * 0.5f
            val path = Path()
            while (x > -step) {
                var y = step * 0.5f
                while (y < size.height + step) {
                    path.addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), step * 0.18f)); y += step
                }
                x -= step
            }
            drawPath(path, Gold.copy(alpha = 0.06f))
        }
        Column(Modifier.padding(20.dp), content = content)
    }
}

/**
 * نص يصغر خطه تلقائياً ليتسع في مساحته بدل أن يكبر الإطار، حتى تبقى المربعات متساوية مهما طال العنوان.
 */
@Composable
fun AutoSizeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    minScale: Float = 0.6f,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Center,
) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    val base = style.fontSize
    Text(
        text, modifier.drawWithContent { if (ready) drawContent() },
        style = style.copy(fontSize = base * scale, lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight),
        color = color, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis, softWrap = true,
        onTextLayout = { r ->
            if ((r.hasVisualOverflow || r.lineCount > maxLines) && scale > minScale) scale = (scale - 0.06f).coerceAtLeast(minScale)
            else ready = true
        },
    )
}

/** مربع قسم بحجم ثابت: كل المربعات في الصف متساوية، والخط يصغر عند طول العنوان. */
@Composable
fun SectionTile(title: String, icon: ImageVector, modifier: Modifier = Modifier, subtitle: String? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(if (subtitle != null) 124.dp else 112.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                AutoSizeText(title, MaterialTheme.typography.titleSmall, Modifier.fillMaxWidth(), maxLines = 2)
            }
            if (subtitle != null) AutoSizeText(subtitle, MaterialTheme.typography.labelSmall, Modifier.fillMaxWidth(), maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ListRow(title: String, subtitle: String? = null, leading: @Composable (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null, subtitleLines: Int = 2) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = subtitleLines, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
    }
}

@Composable
fun NumberBadge(n: String, modifier: Modifier = Modifier) {
    Box(modifier.size(38.dp), contentAlignment = Alignment.Center) {
        StarOrnament(38.dp, MaterialTheme.colorScheme.secondary)
        Text(n, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, onColor: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = onColor,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 3.dp))
}

/** شريط مصدر يظهر أسفل كل نص شرعي. */
@Composable
fun SourceLine(text: String) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 6.dp)) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(14.dp).padding(top = 3.dp), tint = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun NoticeCard(text: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)) {
        Row(Modifier.padding(12.dp)) {
            Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StarOrnament(40.dp)
            Spacer(Modifier.height(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun FavButton(kind: String, id: String, title: String) {
    val ctx = LocalContext.current
    val db = remember { com.zad.muslim.data.UserDb.get(ctx) }
    var fav by remember(kind, id) { mutableStateOf(db.isFav(kind, id)) }
    IconButton(onClick = { fav = db.toggleFav(kind, id, title) }) {
        Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "المفضلة", tint = if (fav) Color(0xFFC0392B) else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

object Share {
    fun text(ctx: Context, body: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${com.zad.muslim.util.Arabic.quranForExport(body)}\n\n— من تطبيق منهل المسلم")
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copy(ctx: Context, body: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("منهل المسلم", com.zad.muslim.util.Arabic.quranForExport(body)))
        Toast.makeText(ctx, "تم النسخ مع المصدر", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ShareCopyButtons(body: String) {
    val ctx = LocalContext.current
    IconButton(onClick = { Share.copy(ctx, body) }) { Icon(Icons.Filled.ContentCopy, "نسخ", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    IconButton(onClick = { Share.text(ctx, body) }) { Icon(Icons.Filled.Share, "مشاركة", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(
    indication = null, interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(), onClick = onClick
)
