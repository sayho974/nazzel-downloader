package com.sayho.sayload.ui.library

import com.sayho.sayload.i18n.Tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.db.LibraryItemEntity
import com.sayho.sayload.ui.components.EmptyState
import com.sayho.sayload.ui.components.Thumbnail
import com.sayho.sayload.ui.player.PlayerActivity

@Composable
fun LibraryScreen(
    onOpenMusic: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val query by viewModel.queryFlow.collectAsStateWithLifecycle()
    val sort by viewModel.sortFlow.collectAsStateWithLifecycle()
    val kind by viewModel.kindFlow.collectAsStateWithLifecycle()
    val unlocked by viewModel.unlockedFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LibraryItemEntity?>(null) }
    var renameValue by remember { mutableStateOf("") }

    val biometricAvailable = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun unlockWithBiometric() {
        val activity = context as? FragmentActivity ?: run { showPinDialog = true; return }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.unlock()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    showPinDialog = true
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(Tr.t("فتح المكتبة الخاصة"))
                .setNegativeButtonText(Tr.t("إلغاء"))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, settings.autoLockOnLeave, unlocked) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && settings.autoLockOnLeave) viewModel.lock()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.weight(1f),
                placeholder = { Text(Tr.t("ابحث في مكتبتك")) },
                singleLine = true
            )
            IconButton(onClick = onOpenMusic) {
                Icon(Icons.Filled.QueueMusic, contentDescription = Tr.t("مشغل الموسيقى"))
            }
            IconButton(onClick = {
                when {
                    unlocked -> viewModel.lock()
                    settings.pinHash.isBlank() -> viewModel.unlock()
                    settings.biometricUnlock && biometricAvailable -> unlockWithBiometric()
                    else -> showPinDialog = true
                }
            }) {
                Icon(
                    if (unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = Tr.t("قفل المكتبة الخاصة")
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL" to Tr.t("الكل"), "VIDEO" to Tr.t("فيديو"), "AUDIO" to Tr.t("صوت"), "IMAGE" to Tr.t("صور")).forEach { (value, label) ->
                FilterChip(selected = kind == value, onClick = { viewModel.setKind(value) }, label = { Text(label) })
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LibrarySort.entries.forEach { option ->
                AssistChip(
                    onClick = { viewModel.setSort(option) },
                    label = { Text(option.label) },
                    leadingIcon = if (sort == option) {
                        { Text("•") }
                    } else null
                )
            }
        }

        if (items.isEmpty()) {
            EmptyState(Tr.t("المكتبة فارغة"), Tr.t("أي ملف تحمّله سيظهر هنا"))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(items, key = { it.id }) { item ->
                    LibraryCard(
                        item = item,
                        onPlay = { viewModel.play(item) },
                        onShare = { viewModel.share(item) },
                        onRename = {
                            renameTarget = item
                            renameValue = item.title
                        },
                        onDelete = { viewModel.delete(item) },
                        onPrivate = { viewModel.moveToPrivate(item) }
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(Tr.t("فتح المكتبة الخاصة")) },
            text = {
                Column {
                    Text(Tr.t("أدخل رمز القفل"), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = false },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = pinError
                    )
                    if (pinError) Text(Tr.t("رمز غير صحيح"), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (viewModel.unlockWithPin(pinInput)) {
                        showPinDialog = false
                        pinInput = ""
                    } else {
                        pinError = true
                    }
                }) { Text(Tr.t("فتح")) }
            },
            dismissButton = {
                Row {
                    if (settings.biometricUnlock && biometricAvailable) {
                        TextButton(onClick = {
                            showPinDialog = false
                            unlockWithBiometric()
                        }) { Text(Tr.t("البصمة")) }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text(Tr.t("إلغاء")) }
                }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(Tr.t("إعادة تسمية")) },
            text = {
                OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rename(target, renameValue)
                    renameTarget = null
                }) { Text(Tr.t("حفظ")) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text(Tr.t("إلغاء")) } }
        )
    }
}

@Composable
private fun LibraryCard(
    item: LibraryItemEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onPrivate: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable { onPlay() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(item.thumbnail, Modifier.size(width = 96.dp, height = 56.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    listOf(
                        when (item.kind) {
                            "AUDIO" -> Tr.t("صوت")
                            "IMAGE" -> Tr.t("صورة")
                            else -> Tr.t("فيديو")
                        },
                        FileNamer.formatBytes(item.sizeBytes),
                        FileNamer.formatDuration(item.durationMs / 1000)
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.isPrivate) {
                    Text(Tr.t("خاصة"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, contentDescription = Tr.t("تشغيل")) }
            IconButton(onClick = onShare) { Icon(Icons.Filled.Share, contentDescription = Tr.t("مشاركة")) }
            IconButton(onClick = onRename) { Icon(Icons.Filled.LockOpen, contentDescription = Tr.t("إعادة تسمية")) }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = Tr.t("حذف")) }
        }
    }
}
