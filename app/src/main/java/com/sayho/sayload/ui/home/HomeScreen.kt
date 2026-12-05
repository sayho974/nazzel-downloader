package com.sayho.sayload.ui.home

import com.sayho.sayload.i18n.Tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.ui.BrowserBus
import com.sayho.sayload.ui.analysis.AnalysisContent
import com.sayho.sayload.ui.components.EmptyState
import com.sayho.sayload.ui.components.MediaRow
import com.sayho.sayload.ui.components.SectionTitle
import com.sayho.sayload.ui.components.Thumbnail


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val homeReset by HomeBus.reset.collectAsStateWithLifecycle()
    LaunchedEffect(homeReset) {
        if (homeReset > 0) viewModel.clearSearch()
    }
    val snackbar = remember { SnackbarHostState() }
    val searches by viewModel.searches.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val music by viewModel.musicTracks.collectAsStateWithLifecycle()
    val watched by viewModel.recentWatched.collectAsStateWithLifecycle()
    var clipboardUrl by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiContext = androidx.compose.ui.platform.LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val manager = uiContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as? android.content.ClipboardManager
                val text = manager?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                val found = Regex("https?://[^\\s\"']+").find(text ?: "")?.value
                if (found != null && found != state.url) clipboardUrl = found else clipboardUrl = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(settings.showTrending) {
        if (settings.showTrending) {
            kotlinx.coroutines.delay(3000)
            viewModel.loadTrending()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("بحث", "YouTube", "الموسيقى", "المزيد").forEachIndexed { index, label ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable {
                                        when (index) {
                                            1 -> { BrowserBus.open("https://m.youtube.com"); navController.navigate("browser") }
                                            2 -> navController.navigate("music")
                                            3 -> navController.navigate("sites")
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    Tr.t(label),
                                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (index == 0) com.sayho.sayload.ui.home.SayOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                if (index == 0) {
                                    Box(
                                        Modifier
                                            .size(width = 28.dp, height = 3.dp)
                                            .background(com.sayho.sayload.ui.home.SayOrange, RoundedCornerShape(2.dp))
                                    )
                                } else Spacer(Modifier.height(3.dp))
                            }
                        }
                    }
                    clipboardUrl?.let { detected ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Tr.t("تم اكتشاف رابط في الحافظة"),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                clipboardUrl = null
                                viewModel.useClipboardUrl(detected)
                            }) { Text(Tr.t("فتح")) }
                        }
                    }
                }
            }

            searchHub(viewModel, state, searches.map { it.query }, navController)

            val order = if (state.resultsMode) emptyList() else settings.homeOrder.split(",").filter { it.isNotBlank() }
            order.forEach { section ->
                when (section) {
                    "PLATFORMS" -> if (settings.showPlatforms) platformsSection(navController, settings)
                    "TRENDING" -> if (settings.showTrending) trendingSection(viewModel, state)
                    "MUSIC" -> if (settings.showMusic) musicSection(music) { navController.navigate("music") }
                    "WATCHED" -> if (settings.showWatched) watchedSection(watched) { entry ->
                        runCatching {
                            uiContext.startActivity(
                                android.content.Intent(
                                    uiContext,
                                    com.sayho.sayload.ui.player.PlayerActivity::class.java
                                )
                                    .putExtra("uri", entry.uri)
                                    .putExtra("title", entry.title)
                                    .putExtra("mime", entry.mimeType)
                            )
                        }
                    }
                    "RECENT" -> if (settings.showRecent) recentSection(recent)
                }
            }


            

            

            
            item { Spacer(Modifier.height(24.dp)) }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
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
                onOpenPlaylist = {
                    val url = state.info!!.url
                    viewModel.dismissInfo()
                    navController.navigate("playlist?url=" + android.net.Uri.encode(url))
                }
            )
        }
    }

    if (state.quickEntry != null) {
        ModalBottomSheet(onDismissRequest = viewModel::dismissQuick) {
            QuickDownloadContent(
                info = state.quickInfo,
                error = state.quickError,
                onDownload = viewModel::quickDownload,
                onSubtitles = viewModel::toggleSubtitles,
                knownTitle = state.quickEntry?.title,
                knownDurationSec = state.quickEntry?.durationSec ?: 0
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.searchSection(
    viewModel: HomeViewModel,
    state: HomeUiState,
    searches: List<com.sayho.sayload.data.db.SearchHistoryEntity>
) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(Tr.t("ابحث في يوتيوب")) },
                        singleLine = true
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = viewModel::search, enabled = !state.searching) {
                        Text(if (state.searching) "..." else Tr.t("بحث"))
                    }
                }
            }

            if (state.suggestions.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        state.suggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.setSearchQuery(suggestion)
                                        viewModel.search()
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.searchSort == "RELEVANCE",
                            onClick = { viewModel.setSearchSort("RELEVANCE") },
                            label = { Text(Tr.t("الأكثر صلة")) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.searchSort == "DATE",
                            onClick = { viewModel.setSearchSort("DATE") },
                            label = { Text(Tr.t("الأحدث")) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.searchDuration == "ALL",
                            onClick = { viewModel.setSearchDuration("ALL") },
                            label = { Text(Tr.t("كل المدد")) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.searchDuration == "SHORT",
                            onClick = { viewModel.setSearchDuration("SHORT") },
                            label = { Text(Tr.t("أقل من 4 د")) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.searchDuration == "MEDIUM",
                            onClick = { viewModel.setSearchDuration("MEDIUM") },
                            label = { Text(Tr.t("4-20 د")) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.searchDuration == "LONG",
                            onClick = { viewModel.setSearchDuration("LONG") },
                            label = { Text(Tr.t("أكثر من 20 د")) }
                        )
                    }
                }
            }

            if (state.searchResults.isNotEmpty()) {
                item { SectionTitle(Tr.t("نتائج البحث"), Tr.t("مسح")) { viewModel.clearSearch() } }
                items(state.searchResults) { entry ->
                    MediaRow(
                        title = entry.title,
                        subtitle = listOfNotNull(
                            entry.uploader,
                            FileNamer.formatDuration(entry.durationSec)
                        ).joinToString(" • "),
                        thumbnail = entry.thumbnail,
                        onClick = { viewModel.openEntry(entry) }
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(onClick = viewModel::loadMore, enabled = !state.searching) {
                            Text(if (state.searching) Tr.t("جارٍ التحليل...") else Tr.t("المزيد"))
                        }
                    }
                }
            }
            }

private fun androidx.compose.foundation.lazy.LazyListScope.platformsSection(
    navController: NavController,
    settings: com.sayho.sayload.data.Settings
) {
            item { SectionTitle(Tr.t("المنصات المدعومة")) }
            item {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .padding(horizontal = 12.dp),
                    userScrollEnabled = false
                ) {
                    val platforms = visiblePlatforms(settings.platformOrder, settings.hiddenPlatforms)
                    items(platforms.size) { index ->
                        val platform = platforms[index]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .padding(8.dp)
                                .clickable {
                                    BrowserBus.open(platform.url)
                                    navController.navigate("browser")
                                }
                        ) {
                            com.sayho.sayload.ui.components.BrandIcon(platform.url, 52.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                Tr.t(platform.name),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            }

private fun androidx.compose.foundation.lazy.LazyListScope.trendingSection(
    viewModel: HomeViewModel,
    state: HomeUiState
) {
            if (state.loadingTrending) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp) }
                }
            } else if (state.trending.isNotEmpty()) {
                item { SectionTitle(Tr.t("الرائج الآن")) }
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        items(state.trending) { entry ->
                            Column(
                                modifier = Modifier
                                    .width(170.dp)
                                    .padding(end = 10.dp)
                                    .clickable { viewModel.downloadTrending(entry) }
                            ) {
                                Thumbnail(entry.thumbnail, Modifier
                                    .fillMaxWidth()
                                    .height(96.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    entry.title,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    FileNamer.formatDuration(entry.durationSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            }

private fun androidx.compose.foundation.lazy.LazyListScope.musicSection(
    tracks: List<com.sayho.sayload.data.db.LibraryItemEntity>,
    onOpenAll: () -> Unit
) {
    item { SectionTitle(Tr.t("الموسيقى"), Tr.t("فتح المشغل")) { onOpenAll() } }
    if (tracks.isEmpty()) {
        item { EmptyState(Tr.t("لا توجد ملفات صوتية"), Tr.t("نزّل ملفات صوتية أو MP3 لتظهر هنا في المشغل")) }
    } else {
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(tracks) { track ->
                    Column(
                        modifier = Modifier
                            .width(170.dp)
                            .padding(end = 10.dp)
                            .clickable { onOpenAll() }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("♪", style = MaterialTheme.typography.headlineMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            track.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            FileNamer.formatBytes(track.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.watchedSection(
    recent: List<com.sayho.sayload.data.db.WatchEntity>,
    onOpen: (com.sayho.sayload.data.db.WatchEntity) -> Unit
) {
    item { SectionTitle(Tr.t("شوهد مؤخراً")) }
    if (recent.isEmpty()) {
        item { EmptyState(Tr.t("لا توجد عناصر في هذا القسم")) }
    } else {
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(recent.take(8)) { entry ->
                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .padding(end = 10.dp)
                            .clickable { onOpen(entry) }
                    ) {
                        Text(
                            entry.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            if (entry.kind == "AUDIO") Tr.t("صوت") else Tr.t("فيديو"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.recentSection(
    recent: List<com.sayho.sayload.data.db.DownloadEntity>
) {
            item { SectionTitle(Tr.t("آخر التحميلات")) }
            if (recent.isEmpty()) {
                item { EmptyState(Tr.t("لا توجد تحميلات بعد"), Tr.t("الصق رابطاً في الأعلى أو شارك رابطاً من أي تطبيق")) }
            } else {
                items(recent.take(6)) { item ->
                    MediaRow(
                        title = item.title,
                        subtitle = listOfNotNull(item.qualityLabel, FileNamer.formatBytes(item.totalBytes))
                            .joinToString(" • "),
                        thumbnail = item.thumbnail
                    )
                }
            }
            }
