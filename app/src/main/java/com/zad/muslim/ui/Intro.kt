package com.zad.muslim.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.R
import com.zad.muslim.ui.theme.Cairo
import com.zad.muslim.ui.theme.Gold
import com.zad.muslim.ui.theme.GoldSoft
import com.zad.muslim.ui.theme.Naskh
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Emerald = androidx.compose.ui.graphics.Color(0xFF0B3B2D)

/**
 * شاشة البداية المتحركة لـ«منهل المسلم»: تكمل شاشة النظام (نفس الخلفية والشعار) ثم يظهر الاسم
 * بحركة هادئة وتتلاشى إلى التطبيق. مدتها نحو ثانية ونصف، ولا تظهر عند الفتح من إشعار.
 */
@Composable
fun IntroSplash(onDone: () -> Unit) {
    val logoScale = remember { Animatable(0.82f) }
    val nameAlpha = remember { Animatable(0f) }
    val nameShift = remember { Animatable(14f) }
    val ornament = remember { Animatable(0f) }
    val all = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { logoScale.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        launch { ornament.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        delay(250)
        launch { nameShift.animateTo(0f, tween(550, easing = FastOutSlowInEasing)) }
        nameAlpha.animateTo(1f, tween(550))
        delay(550)
        all.animateTo(0f, tween(380))
        onDone()
    }
    Box(Modifier.fillMaxSize().alpha(all.value).background(Emerald), contentAlignment = Alignment.Center) {
        // نجمة ثمانية خفيفة تدور قليلاً خلف الشعار
        Canvas(Modifier.size(300.dp).alpha(0.18f * ornament.value)) {
            val s = size.minDimension * 0.62f
            val tl = Offset((size.width - s) / 2, (size.height - s) / 2)
            rotate(ornament.value * 22.5f) {
                drawRect(Gold, tl, androidx.compose.ui.geometry.Size(s, s), style = Stroke(2.dp.toPx()))
                rotate(45f) { drawRect(Gold, tl, androidx.compose.ui.geometry.Size(s, s), style = Stroke(2.dp.toPx())) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(112.dp).scale(logoScale.value), tint = Color0)
            Spacer(Modifier.height(22.dp))
            Column(Modifier.alpha(nameAlpha.value).offset(y = nameShift.value.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("منهل المسلم", style = TextStyle(fontFamily = Naskh, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = GoldSoft))
                Spacer(Modifier.height(4.dp))
                Text("Manhal Al Muslim", style = TextStyle(fontFamily = Cairo, fontSize = 15.sp, letterSpacing = 2.sp, color = Gold))
            }
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFFD4B062)
