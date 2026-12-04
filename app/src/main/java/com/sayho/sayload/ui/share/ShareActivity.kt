package com.sayho.sayload.ui.share

import com.sayho.sayload.i18n.Tr
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.ui.analysis.AnalysisContent
import com.sayho.sayload.ui.theme.NazzelTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ShareActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: ShareViewModel = hiltViewModel()
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = Settings())
            val state by viewModel.state.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) { viewModel.handleIntent(intent) }
            LaunchedEffect(state.finished) {
                if (state.finished) {
                    Toast.makeText(this@ShareActivity, Tr.t("بدأ التحميل"), Toast.LENGTH_SHORT).show()
                    finish()
                }
            }

            NazzelTheme(settings.theme) {
                ShareSheet(
                    state = state,
                    settings = settings,
                    onDownload = viewModel::download,
                    onRetry = viewModel::retry,
                    onClose = { finish() },
                    onOpenApp = {
                        val intent = android.content.Intent(this@ShareActivity, com.sayho.sayload.ui.MainActivity::class.java)
                        startActivity(intent)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun ShareSheet(
    state: ShareUiState,
    settings: Settings,
    onDownload: (com.sayho.sayload.data.FormatOption, com.sayho.sayload.data.DownloadOptions) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onOpenApp: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { },
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    Tr.t("تحميل بواسطة نزّل"),
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                when {
                    state.analyzing -> com.sayho.sayload.ui.home.QuickDownloadContent(
                        info = null,
                        error = null,
                        onDownload = {},
                        onMore = {},
                        onSubtitles = {}
                    )

                    state.info != null && !state.info.isPlaylist -> com.sayho.sayload.ui.home.QuickDownloadContent(
                        info = state.info,
                        error = state.error,
                        onDownload = { f -> onDownload(f, com.sayho.sayload.data.DownloadOptions()) },
                        onMore = onOpenApp,
                        onSubtitles = {}
                    )

                    state.info != null -> AnalysisContent(
                        info = state.info,
                        defaultTab = settings.shareDefaultTab,
                        defaultQuality = settings.shareDefaultQuality,
                        isPrivate = false,
                        busy = state.downloading,
                        onDownload = onDownload,
                        onOpenApp = onOpenApp,
                        onOpenPlaylist = onOpenApp,
                        error = state.error,
                        onRetry = onRetry
                    )

                    else -> Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            state.error ?: Tr.t("رابط غير مدعوم"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = onRetry) { Text(Tr.t("إعادة المحاولة")) }
                        TextButton(onClick = onOpenApp) { Text(Tr.t("فتح التطبيق")) }
                    }
                }
            }
        }
    }
}
