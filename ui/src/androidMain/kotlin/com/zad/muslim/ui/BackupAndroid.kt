package com.zad.muslim.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberBackupExporter(onDone: (error: String?) -> Unit): (fileName: String, content: String) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf("") }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(pending.toByteArray()) }
        }.onSuccess { onDone(null) }.onFailure { onDone(it.message ?: "") }
        pending = ""
    }
    return { name, content -> pending = content; exporter.launch(name) }
}

@Composable
actual fun rememberBackupImporter(onText: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            // حد أعلى للحجم: النسخة الحقيقية لا تتجاوز بضع مئات من الكيلوبايت
            ctx.contentResolver.openInputStream(uri)!!.use { s ->
                val bytes = s.readNBytesCompat(10 * 1024 * 1024 + 1)
                require(bytes.size <= 10 * 1024 * 1024) { "الملف أكبر من المتوقع" }
                String(bytes, Charsets.UTF_8)
            }
        }.onSuccess(onText).onFailure { onError(it.message ?: "") }
    }
    return { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
}

actual val showNotificationPermissionButton: Boolean get() = Build.VERSION.SDK_INT >= 33

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024)
    while (out.size() < max) {
        val n = read(b, 0, minOf(b.size, max - out.size()))
        if (n <= 0) break
        out.write(b, 0, n)
    }
    return out.toByteArray()
}
