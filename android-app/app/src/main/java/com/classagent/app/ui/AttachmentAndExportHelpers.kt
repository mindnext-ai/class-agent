package com.classagent.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable

@Immutable
data class PendingAttachment(
    val label: String,
    val isImage: Boolean,
    val previewBitmap: Bitmap? = null,
    val textExcerpt: String? = null,
)

/**
 * Helpers for sharing/exporting AI notes as clean Markdown and reading document metadata.
 */
object AttachmentAndExportHelpers {
    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "csv", "json", "py", "kt", "java",
        "c", "cpp", "h", "hpp", "js", "ts", "xml", "yml", "yaml", "log",
    )

    fun readTextExcerpt(context: Context, uri: Uri, displayName: String, maxChars: Int = 2400): String? {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        val isPlainText = mime.startsWith("text/") || ext in TEXT_EXTENSIONS
        if (!isPlainText) return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read <= 0) null
                else String(buf, 0, read)
                    .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
                    .trim()
                    .takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }
    fun shareMarkdown(context: Context, title: String, content: String) {
        val text = buildString {
            appendLine("# $title")
            appendLine()
            append(content.removeSuffix("▍").trim())
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "分享 / 导出笔记"))
    }

    fun queryDisplayName(context: Context, uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }
}
