@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.zad.muslim.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject

private fun topVc(): UIViewController? {
    var c = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (c?.presentedViewController != null) c = c.presentedViewController
    return c
}

/** التصدير: يُكتب الملف مؤقتاً ثم تفتح نافذة المشاركة (ومنها «حفظ في الملفات» أو iCloud أو الإرسال). */
@Composable
actual fun rememberBackupExporter(onDone: (error: String?) -> Unit): (fileName: String, content: String) -> Unit = { name, content ->
    runCatching {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)
        val ok = NSString.create(string = content).writeToURL(url, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        require(ok) { "write failed" }
        val vc = UIActivityViewController(activityItems = listOf(url), applicationActivities = null)
        vc.completionWithItemsHandler = { _, completed, _, _ -> if (completed) onDone(null) }
        topVc()?.presentViewController(vc, animated = true, completion = null)
    }.onFailure { onDone(it.message ?: "") }
}

private class PickerDelegate(val onText: (String) -> Unit, val onError: (String) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val access = url.startAccessingSecurityScopedResource()
        try {
            val text = NSString.stringWithContentsOfURL(url, encoding = NSUTF8StringEncoding, error = null)
            if (text == null) onError("تعذّرت قراءة الملف")
            else if (text.length > 10 * 1024 * 1024) onError("الملف أكبر من المتوقع")
            else onText(text)
        } finally {
            if (access) url.stopAccessingSecurityScopedResource()
        }
    }
}

@Composable
actual fun rememberBackupImporter(onText: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
    val delegate = remember { PickerDelegate(onText, onError) }
    return {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON, UTTypePlainText), asCopy = true)
        picker.delegate = delegate
        topVc()?.presentViewController(picker, animated = true, completion = null)
    }
}

actual val showNotificationPermissionButton: Boolean get() = true
