package com.zad.muslim.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** كل مفتاح إعدادات في Prefs.kt و ZadPrefs.kt يجب أن يُستعاد من النسخة الاحتياطية أو يُستثنى عمداً، حتى لا يُنسى مفتاح جديد. */
class BackupKeysTest {
    @Test fun everyPrefKeyIsClassified() {
        val src = File("src/main/java/com/zad/muslim/data/Prefs.kt").readText().substringBefore("companion object") +
            File("../shared/src/commonMain/kotlin/com/zad/muslim/data/ZadPrefs.kt").readText().substringBefore("companion object")
        val keys = Regex("""(?:bool|int|str|long|float|getString|getInt|getBoolean|getLong|getFloat|put|putInt|putLong|putString|putBoolean|putFloat)\("([a-z0-9_]+)"""")
            .findAll(src).map { it.groupValues[1] }.toSet() - setOf("t", "v")
        val missing = keys - Prefs.BACKUP_KEYS - Prefs.DEVICE_KEYS
        assertTrue("مفاتيح غير مصنّفة: $missing", missing.isEmpty())
    }
}
