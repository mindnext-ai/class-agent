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
)

/**
 * Helpers for sharing/exporting AI notes as clean Markdown and reading document metadata.
 */
object AttachmentAndExportHelpers {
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
