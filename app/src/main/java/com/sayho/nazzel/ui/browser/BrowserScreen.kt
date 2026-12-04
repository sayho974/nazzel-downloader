package com.sayho.nazzel.ui.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.nazzel.ui.BrowserBus
import com.sayho.nazzel.ui.analysis.AnalysisContent
import com.sayho.nazzel.ui.home.HomeViewModel

private data class BrowserTab(val id: String, val url: String, var title: String)

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tabs = remember { mutableStateListOf(BrowserTab("t1", "https://m.youtube.com", "الرئيسية")) }
    var activeId by remember { mutableStateOf("t1") }
    var address by remember { mutableStateOf("https://m.youtube.com") }
    var reloadKey by remember { mutableStateOf(0) }
    val webViews = remember { mutableMapOf<String, WebView>() }
    var currentUrl by remember { mutableStateOf("https://m.youtube.com") }

    fun newTab(url: String) {
        val id = "t${System.currentTimeMillis()}"
        tabs.add(BrowserTab(id, url, url))
        activeId = id
        address = url
        currentUrl = url
    }

    LaunchedEffect(Unit) {
        BrowserBus.pendingUrl.collect { pending ->
            if (pending != null) {
                val consumed = BrowserBus.consume()
                if (consumed != null) newTab(consumed)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("عنوان الموقع أو رابط") }
            )
            IconButton(onClick = {
                var target = address.trim()
                if (!target.startsWith("http")) target = "https://$target"
                webViews[activeId]?.loadUrl(target)
                currentUrl = target
            }) { Icon(Icons.Filled.Refresh, contentDescription = "انتقال") }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(tabs, key = { it.id }) { tab ->
                AssistChip(
                    onClick = { activeId = tab.id; address = tab.url },
                    label = {
                        Text(
                            tab.title.take(22),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            modifier = Modifier.size(18.dp),
                            onClick = {
                                webViews.remove(tab.id)?.destroy()
                                tabs.remove(tab)
                                if (activeId == tab.id) {
                                    tabs.firstOrNull()?.let { activeId = it.id }
                                }
                            }
                        ) { Icon(Icons.Filled.Close, contentDescription = "إغلاق") }
                    }
                )
            }
            item {
                IconButton(onClick = { newTab("https://m.youtube.com") }) {
                    Icon(Icons.Filled.Add, contentDescription = "تبويب جديد")
                }
            }
        }

        Box(Modifier.weight(1f)) {
            key(activeId) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        webViews.getOrPut(activeId) {
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        url?.let {
                                            currentUrl = it
                                            address = it
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        url?.let {
                                            currentUrl = it
                                            address = it
                                            val index = tabs.indexOfFirst { tab -> tab.id == activeId }
                                            if (index >= 0) {
                                                tabs[index] = tabs[index].copy(
                                                    url = it,
                                                    title = view?.title ?: it
                                                )
                                            }
                                        }
                                    }
                                }
                                setDownloadListener { url, _, _, _, _ ->
                                    viewModel.setUrl(url)
                                    viewModel.analyze()
                                }
                                loadUrl(tabs.firstOrNull { it.id == activeId }?.url ?: "https://m.youtube.com")
                            }
                        }
                    }
                )
            }

            FloatingActionButton(
                onClick = {
                    viewModel.setUrl(currentUrl)
                    viewModel.analyze()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Text(" تحميل", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { it.destroy() }
            webViews.clear()
        }
    }

    if (state.info != null) {
        ModalBottomSheet(onDismissRequest = viewModel::dismissInfo) {
            AnalysisContent(
                info = state.info!!,
                defaultTab = "VIDEO",
                defaultQuality = "1080p",
                isPrivate = false,
                busy = state.busy,
                onDownload = { format, isPrivate -> viewModel.download(format, isPrivate) },
                onOpenApp = { viewModel.dismissInfo() },
                error = state.error
            )
        }
    }
}
