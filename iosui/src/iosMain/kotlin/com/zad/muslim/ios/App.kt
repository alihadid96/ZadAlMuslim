package com.zad.muslim.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.ios.res.Res
import com.zad.muslim.ios.res.cairo_bold
import com.zad.muslim.ios.res.cairo_regular
import com.zad.muslim.ios.res.hafs
import com.zad.muslim.util.Arabic
import org.jetbrains.compose.resources.Font

private val Green = Color(0xFF0B3B2D)
private val Gold = Color(0xFFC9A24B)
private val Cream = Color(0xFFFBF7EE)
private val Ink = Color(0xFF1F2A24)

/** شاشة تجربة: كل ما فيها مقروء من قاعدة المحتوى ومحسوب بالكود المشترك مع أندرويد. */
@Composable
fun App() {
    val ui = FontFamily(Font(Res.font.cairo_regular, FontWeight.Normal), Font(Res.font.cairo_bold, FontWeight.Bold))
    val quran = FontFamily(Font(Res.font.hafs))
    val data = remember { runCatching { loadProbeData() } }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(Cream).safeDrawingPadding().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().background(Green).padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text("منهل المسلم", color = Gold, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                Text("الكود المشترك وقاعدة البيانات على الآيفون", color = Cream, fontFamily = ui, fontSize = 14.sp)
            }
            val d = data.getOrElse { e ->
                Text("خطأ: ${e.message}", fontFamily = ui, color = Color.Red, modifier = Modifier.padding(16.dp))
                return@Column
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(ui, "مواقيت الصلاة اليوم — ${d.cityName} (${d.date})") {
                    d.times.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            row.forEach { (name, time) ->
                                Column(Modifier.weight(1f)) {
                                    Text(name, fontFamily = ui, fontSize = 13.sp, color = Green, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                    Text(time, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Text("اتجاه القبلة: ${Arabic.digits(d.qibla.toInt())}° من الشمال", fontFamily = ui, fontSize = 13.sp, color = Gold)
                }
                Card(ui, "سورة الفاتحة (من قاعدة البيانات)") {
                    d.fatiha.forEach { a ->
                        Text(a, fontFamily = quran, fontSize = 22.sp, lineHeight = 42.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
                Card(ui, "المحتوى") {
                    Line(ui, "عدد السور", Arabic.digits(d.surahCount))
                    Line(ui, "أقسام الأذكار", Arabic.digits(d.zikrGroups))
                    Line(ui, "نتائج البحث عن «الحمد لله» في القرآن", Arabic.digits(d.searchHits))
                    Spacer(Modifier.height(6.dp))
                    d.firstSurahs.forEach { (name, n) -> Line(ui, "سورة $name", "${Arabic.digits(n)} آية") }
                }
            }
        }
    }
}

@Composable
private fun Line(ui: FontFamily, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontFamily = ui, fontSize = 15.sp, color = Ink)
        Text(value, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Green)
    }
}

@Composable
private fun Card(ui: FontFamily, title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(title, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Green)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
