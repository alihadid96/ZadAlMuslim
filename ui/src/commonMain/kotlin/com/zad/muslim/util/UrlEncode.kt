package com.zad.muslim.util

/**
 * ترميز نص لوضعه في مسار تنقّل، بقواعد Uri.encode في أندرويد نفسها:
 * الحروف اللاتينية والأرقام و _-!.~'()* تبقى كما هي، وكل ما عداها بايتات UTF-8 بصيغة %XX.
 */
fun urlEncode(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = b.toInt() and 0xFF
        val ch = c.toChar()
        if (c < 0x80 && (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch in "_-!.~'()*")) append(ch)
        else { append('%'); append("0123456789ABCDEF"[c shr 4]); append("0123456789ABCDEF"[c and 0xF]) }
    }
}
