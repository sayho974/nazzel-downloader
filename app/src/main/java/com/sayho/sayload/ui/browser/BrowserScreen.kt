package com.sayho.sayload.ui.browser

import com.sayho.sayload.i18n.Tr
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sayho.sayload.ui.BrowserBus
import com.sayho.sayload.ui.analysis.AnalysisContent
import com.sayho.sayload.ui.home.HomeViewModel

private data class BrowserTab(val id: String, val url: String, var title: String)

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tabs = remember { mutableStateListOf(BrowserTab("t1", "https://m.youtube.com", Tr.t("الرئيسية"))) }
    var activeId by remember { mutableStateOf("t1") }
    var address by remember { mutableStateOf("https://m.youtube.com") }
    var reloadKey by remember { mutableStateOf(0) }
    val webViews = remember { mutableMapOf<String, WebView>() }
    var currentUrl by remember { mutableStateOf("https://m.youtube.com") }
    var pageTitle by remember { mutableStateOf("") }
    var showPanel by remember { mutableStateOf(false) }
    var panelTab by remember { mutableStateOf(0) }
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val sniffed by viewModel.sniffed.collectAsStateWithLifecycle()
    var showMedia by remember { mutableStateOf(false) }
    val history by viewModel.browseHistory.collectAsStateWithLifecycle()
    val isBookmarked = bookmarks.any { it.url == currentUrl }

    fun openUrl(raw: String) {
        var target = raw.trim()
        if (!target.startsWith("http")) target = "https://$target"
        webViews[activeId]?.loadUrl(target)
        address = target
        currentUrl = target
        showPanel = false
    }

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
                placeholder = { Text(Tr.t("عنوان الموقع أو رابط")) }
            )
            IconButton(onClick = { openUrl(address) }) {
                Icon(Icons.Filled.Refresh, contentDescription = Tr.t("انتقال"))
            }
            IconButton(onClick = { viewModel.toggleBookmark(currentUrl, pageTitle) }) {
                Icon(
                    if (isBookmarked) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = Tr.t("حفظ في المفضلة")
                )
            }
            IconButton(onClick = { showPanel = true }) {
                Icon(Icons.Outlined.History, contentDescription = Tr.t("السجل والمفضلة"))
            }
            IconButton(onClick = { showMedia = true }, enabled = sniffed.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Download, contentDescription = Tr.t("وسائط مكتشفة"))
                    if (sniffed.isNotEmpty()) {
                        Text(
                            sniffed.size.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }
            }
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
                        ) { Icon(Icons.Filled.Close, contentDescription = Tr.t("إغلاق")) }
                    }
                )
            }
            item {
                IconButton(onClick = { newTab("https://m.youtube.com") }) {
                    Icon(Icons.Filled.Add, contentDescription = Tr.t("تبويب جديد"))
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
                                    // Apps like TikTok/Instagram try deep links (snssdk://, intent://, ...) that a
                                    // WebView cannot open; swallow them instead of showing ERR_UNKNOWN_URL_SCHEME.
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: android.webkit.WebResourceRequest?
                                    ): Boolean {
                                        val u = request?.url ?: return false
                                        val scheme = u.scheme?.lowercase() ?: return false
                                        if (scheme == "http" || scheme == "https" || scheme == "about" ||
                                            scheme == "data" || scheme == "blob" || scheme == "javascript" || scheme == "file"
                                        ) return false
                                        if (scheme == "intent") {
                                            val fallback = runCatching {
                                                android.content.Intent.parseUri(u.toString(), android.content.Intent.URI_INTENT_SCHEME)
                                                    .getStringExtra("browser_fallback_url")
                                            }.getOrNull()
                                            if (!fallback.isNullOrBlank() && fallback.startsWith("http")) view?.loadUrl(fallback)
                                        }
                                        return true
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        url?.takeIf { it.startsWith("http") }?.let {
                                            currentUrl = it
                                            address = it
                                        }
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: android.webkit.WebResourceRequest?
                                    ): android.webkit.WebResourceResponse? {
                                        request?.let { req ->
                                            viewModel.observeRequest(
                                                req.url.toString(),
                                                req.requestHeaders ?: emptyMap()
                                            )
                                        }
                                        return null
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        url?.let {
                                            currentUrl = it
                                            address = it
                                            if (!it.startsWith("about:")) viewModel.startSniffing(it)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        url?.let {
                                            currentUrl = it
                                            address = it
                                            pageTitle = view?.title ?: it
                                            viewModel.recordBrowse(it, view?.title ?: it)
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
                    // single-page sites (Instagram, TikTok, YouTube) change URL without a page load
                    val live = webViews[activeId]?.url?.takeIf { it.startsWith("http") } ?: currentUrl
                    viewModel.setUrl(live)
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
                    Text(Tr.t(" تحميل"), style = MaterialTheme.typography.labelLarge)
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

    if (showPanel) {
        ModalBottomSheet(onDismissRequest = { showPanel = false }) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { panelTab = 0 }) {
                        Text(
                            Tr.t("سجل التصفح"),
                            color = if (panelTab == 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { panelTab = 1 }) {
                        Text(
                            Tr.t("المفضلة"),
                            color = if (panelTab == 1) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (panelTab == 0 && history.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearBrowse) { Text(Tr.t("مسح الكل")) }
                    }
                }
                if (panelTab == 0) {
                    if (history.isEmpty()) {
                        Text(
                            Tr.t("لا يوجد سجل تصفح بعد"),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(420.dp)) {
                            items(history, key = { it.id }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { openUrl(item.url) }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            item.title.ifBlank { item.url },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            item.url,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { viewModel.removeBrowse(item.url) }) {
                                        Icon(Icons.Filled.Close, contentDescription = Tr.t("حذف"))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (bookmarks.isEmpty()) {
                        Text(
                            Tr.t("لا توجد صفحات محفوظة بعد"),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(420.dp)) {
                            items(bookmarks, key = { it.url }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { openUrl(item.url) }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            item.title.ifBlank { item.url },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            item.url,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { viewModel.removeBookmark(item.url) }) {
                                        Icon(Icons.Filled.Close, contentDescription = Tr.t("حذف"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMedia) {
        ModalBottomSheet(onDismissRequest = { showMedia = false }) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Tr.t("وسائط مكتشفة"),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.clearSniffed() }) { Text(Tr.t("مسح")) }
                }
                if (sniffed.isEmpty()) {
                    Text(
                        Tr.t("لا توجد وسائط في هذه الصفحة بعد"),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(420.dp)) {
                        items(sniffed, key = { it.url }) { media ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        media.label + " • " + media.kind,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        when {
                                            media.note == "drm" -> Tr.t("محمي بـ DRM")
                                            media.note == "blob" -> Tr.t("غير قابل للقراءة (blob)")
                                            media.sizeBytes > 0 -> com.sayho.sayload.data.FileNamer.formatBytes(media.sizeBytes)
                                            else -> media.url.take(60)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    enabled = media.playable,
                                    onClick = { viewModel.downloadSniffed(media) }
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = Tr.t("تحميل"))
                                }
                            }
                        }
                    }
                }
            }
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
                onDownload = { format, options -> viewModel.download(format, options) },
                onOpenApp = { viewModel.dismissInfo() },
                error = state.error
            )
        }
    }
}
