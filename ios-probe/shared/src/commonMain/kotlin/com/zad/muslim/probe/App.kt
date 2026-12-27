package com.zad.muslim.probe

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.probe.res.Res
import com.zad.muslim.probe.res.cairo_bold
import com.zad.muslim.probe.res.cairo_regular
import com.zad.muslim.probe.res.hafs
import com.zad.muslim.probe.res.naskh_bold
import org.jetbrains.compose.resources.Font

private val Green = Color(0xFF0B3B2D)
private val Gold = Color(0xFFC9A24B)
private val Cream = Color(0xFFFBF7EE)
private val Ink = Color(0xFF1F2A24)

// سورة الفاتحة كما هي في قاعدة بيانات التطبيق (جدول ayah)
private val FATIHA = listOf(
    "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ",
    "ٱلۡحَمۡدُ لِلَّهِ رَبِّ ٱلۡعَٰلَمِينَ",
    "ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ",
    "مَٰلِكِ يَوۡمِ ٱلدِّينِ",
    "إِيَّاكَ نَعۡبُدُ وَإِيَّاكَ نَسۡتَعِينُ",
    "ٱهۡدِنَا ٱلصِّرَٰطَ ٱلۡمُسۡتَقِيمَ",
    "صِرَٰطَ ٱلَّذِينَ أَنۡعَمۡتَ عَلَيۡهِمۡ غَيۡرِ ٱلۡمَغۡضُوبِ عَلَيۡهِمۡ وَلَا ٱلضَّآلِّينَ",
)

private const val HADITH = "إنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى"

// نفس طريقة التطبيق (util/Arabic.kt): خط حفص يرسم رقم الآية المزخرف من الرمز 0xFC00 + n − 1
private fun ayahMark(n: Int): String = "\u00A0" + (0xFC00 + n - 1).toChar()

@Composable
fun App() {
    val ui = FontFamily(Font(Res.font.cairo_regular, FontWeight.Normal), Font(Res.font.cairo_bold, FontWeight.Bold))
    val quran = FontFamily(Font(Res.font.hafs))
    val naskh = FontFamily(Font(Res.font.naskh_bold, FontWeight.Bold))

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            Modifier.fillMaxSize().background(Cream).safeDrawingPadding().verticalScroll(rememberScrollState()),
        ) {
            Column(
                Modifier.fillMaxWidth().background(Green).padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Text("منهل المسلم", color = Gold, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                Text("تجربة نسخة الآيفون", color = Cream, fontFamily = ui, fontSize = 15.sp)
            }

            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Card(ui, "سورة الفاتحة") {
                    FATIHA.forEachIndexed { i, ayah ->
                        Text(
                            ayah + ayahMark(i + 1),
                            fontFamily = quran, fontSize = 24.sp, lineHeight = 46.sp, color = Ink,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Card(ui, "حديث") {
                    Text(HADITH, fontFamily = naskh, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 36.sp, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("متفق عليه — البخاري ١، مسلم ١٩٠٧", fontFamily = ui, fontSize = 13.sp, color = Gold)
                }
                Row(
                    Modifier.fillMaxWidth().background(Green, RoundedCornerShape(16.dp)).padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("الصلاة القادمة", fontFamily = ui, fontSize = 13.sp, color = Cream)
                        Text("العصر", fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Gold)
                    }
                    Text("٠٢:٤٥", fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Cream)
                }
            }
        }
    }
}

@Composable
private fun Card(ui: FontFamily, title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Color.White, RoundedCornerShape(16.dp))
            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(title, fontFamily = ui, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Green)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
