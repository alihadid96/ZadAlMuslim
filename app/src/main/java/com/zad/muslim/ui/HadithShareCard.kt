package com.zad.muslim.ui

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

