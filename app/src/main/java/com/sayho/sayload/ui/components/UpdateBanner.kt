package com.sayho.sayload.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.data.UpdateChecker
import com.sayho.sayload.i18n.Tr
import kotlinx.coroutines.launch

private fun fileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
}

/** Tells the user a newer build is out and installs it from inside the app. */
@Composable
fun UpdateBanner() {
    val context = LocalContext.current
    val info by UpdateChecker.available.collectAsStateWithLifecycle()
    val current = info ?: return
    var hidden by remember(current.tag) { mutableStateOf(false) }
    var dialog by remember(current.tag) { mutableStateOf(false) }
    var busy by remember(current.tag) { mutableStateOf(false) }
    var progress by remember(current.tag) { mutableStateOf(0) }
    var message by remember(current.tag) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    if (hidden) return

    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                Tr.f("إصدار جديد %s متاح", current.version),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { dialog = true }) { Text(Tr.t("تحديث")) }
            TextButton(onClick = { hidden = true }) { Text(Tr.t("لاحقاً")) }
        }
    }

    if (!dialog) return

    AlertDialog(
        onDismissRequest = { if (!busy) dialog = false },
        title = { Text(Tr.f("تحديث إلى %s", current.version)) },
        text = {
            Column {
                val notes = current.notes.trim()
                if (notes.isNotBlank()) {
                    Text(notes.take(500), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                }
                val size = fileSize(current.sizeBytes)
                if (size.isNotBlank()) {
                    Text(Tr.f("حجم الملف %s", size), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                }
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(Tr.f("جارٍ التنزيل %s%%", progress), style = MaterialTheme.typography.bodySmall)
                }
                message?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    message = null
                    progress = 0
                    scope.launch {
                        val result = runCatching {
                            val file = UpdateChecker.download(context, current) { progress = it }
                            UpdateChecker.install(context, file)
                        }
                        busy = false
                        result.onSuccess { started ->
                            if (started) {
                                dialog = false
                            } else {
                                message = Tr.t("اسمح لـ SayLoad بتثبيت التطبيقات، ثم اضغط تحديث مرة أخرى")
                            }
                        }.onFailure {
                            message = it.message ?: Tr.t("تعذّر تنزيل التحديث")
                        }
                    }
                }
            ) { Text(Tr.t("تنزيل وتثبيت")) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { dialog = false }) { Text(Tr.t("لاحقاً")) }
        }
    )
}
