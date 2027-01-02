package com.classagent.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.PersistedAgentState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Do not create an empty ViewModel, start sync, or mount auto-save on read failure. */
@Composable
internal fun rememberRecoveredState(): PersistedAgentState? {
    val context = LocalContext.current.applicationContext
    var loaded by remember { mutableStateOf<PersistedAgentState?>(null) }
    var failed by remember { mutableStateOf(false) }
    var hasBackup by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        val recover = restore
        failed = false
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (recover) AgentLocalStore.restoreBackup(context).getOrThrow()
                AgentLocalStore.load(context)
            }
        }
        loaded = result.getOrNull()
        if (result.isFailure) {
            hasBackup = runCatching { AgentLocalStore.hasBackup(context) }.getOrDefault(false)
            failed = true
        }
    }
    if (failed) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("无法读取本地学习记录") },
            text = {
                Text(
                    "为保护原文件，已暂停保存和同步。请检查存储空间后重试。" +
                        if (hasBackup) "也可以恢复上一个可用版本，最新改动可能缺失，原文件会另存。" else "",
                )
            },
            confirmButton = {
                TextButton(onClick = { restore = false; attempt++ }) { Text("重试读取") }
            },
            dismissButton = {
                if (hasBackup) {
                    TextButton(onClick = { restore = true; attempt++ }) { Text("恢复备份") }
                }
            },
        )
    }
    return loaded
}
