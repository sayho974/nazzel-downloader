package com.sayho.sayload.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.PlaylistEntry
import com.sayho.sayload.i18n.Tr
import com.sayho.sayload.ui.BrowserBus
import com.sayho.sayload.ui.components.Thumbnail

val SayOrange = Color(0xFFFFA51F)
val SayNavy = Color(0xFF0B1030)

private val popularSearches = listOf("أغاني", "قرآن كريم", "حالات واتساب", "فلسطين", "مباريات", "أفلام")

private data class SiteShortcut(val name: String, val url: String, val color: Color)

private val siteShortcuts = listOf(
    SiteShortcut("YouTube", "https://m.youtube.com", Color(0xFFFF0033)),
    SiteShortcut("Instagram", "https://www.instagram.com", Color(0xFFE1306C)),
    SiteShortcut("Facebook", "https://m.facebook.com", Color(0xFF1877F2)),
    SiteShortcut("TikTok", "https://www.tiktok.com", Color(0xFF00F2EA))
)

private val searchTabs = listOf(
    "ALL" to "الكل",
    "LISTS" to "القوائم",
    "CHANNELS" to "القنوات",
    "GOOGLE" to "Google",
    "TIKTOK" to "Tiktok",
    "FACEBOOK" to "Facebook",
    "INSTAGRAM" to "Instagram"
)

private fun externalSearchUrl(tab: String, query: String): String {
    val q = android.net.Uri.encode(query)
    return when (tab) {
        "GOOGLE" -> "https://www.google.com/search?tbm=vid&q=$q"
        "TIKTOK" -> "https://www.tiktok.com/search?q=$q"
        "FACEBOOK" -> "https://m.facebook.com/search/videos/?q=$q"
        else -> "https://www.instagram.com/explore/search/keyword/?q=$q"
    }
}

fun formatCount(n: Long): String {
    val ar = Tr.lang == "ar"
    return when {
        n >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f", n / 1_000_000.0) + if (ar) " مليون" else "M"
        n >= 1_000 -> (n / 1_000).toString() + if (ar) " ألف" else "K"
        else -> n.toString()
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.searchHub(
    viewModel: HomeViewModel,
    state: HomeUiState,
    recentSearches: List<String>,
    navController: NavController
) {
    if (!state.resultsMode) {
        item {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("SayLoad", color = SayOrange, fontWeight = FontWeight.Black, style = MaterialTheme.typography.displaySmall)
            }
        }
    }
    // ---- search bar
    item {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text(Tr.t("ابحث أو الصق رابطاً")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.submitQuery(state.searchQuery) }),
            leadingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = viewModel::clearSearch) {
                        Icon(Icons.Filled.Close, contentDescription = Tr.t("مسح"))
                    }
                } else {
                    IconButton(onClick = viewModel::pasteFromClipboard) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = Tr.t("لصق"))
                    }
                }
            },
            trailingIcon = {
                if (state.analyzing || state.searching) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = { viewModel.submitQuery(state.searchQuery) }) {
                        Icon(Icons.Filled.ArrowForward, contentDescription = Tr.t("بحث"))
                    }
                }
            }
        )
    }

    if (state.suggestions.isNotEmpty()) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                state.suggestions.forEach { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.searchFor(suggestion) }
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
                        Text(suggestion, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (state.error != null) {
        item {
            Text(
                state.error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
    }

    if (!state.resultsMode) {
        // ---- recent searches
        if (recentSearches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Tr.t("عمليات البحث الأخيرة"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = viewModel::clearAllSearches) {
                        Icon(Icons.Filled.Delete, contentDescription = Tr.t("مسح"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentSearches.take(10).forEach { query ->
                        Box(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                                .clickable { viewModel.submitQuery(query) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(query.take(32), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // ---- popular searches
        item {
            Text(
                Tr.t("عمليات البحث الشائعة"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        item {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                popularSearches.forEach { query ->
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                            .clickable { viewModel.submitQuery(Tr.t(query)) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) { Text(Tr.t(query), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }

        // ---- site shortcuts
        item {
            Text(
                Tr.t("عرض المواقع"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                siteShortcuts.forEach { site ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable {
                                BrowserBus.open(site.url)
                                navController.navigate("browser")
                            }
                            .padding(horizontal = 6.dp)
                    ) {
                        com.sayho.sayload.ui.components.BrandIcon(site.url, 52.dp)
                        Spacer(Modifier.height(4.dp))
                        Text(site.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                SiteIcon(Tr.t("عرض الكل"), SayOrange, null) { navController.navigate("sites") }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        return
    }

    // ---- results mode: tabs
    item {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(searchTabs) { (key, label) ->
                val selected = state.searchTab == key
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable {
                            if (key == "ALL" || key == "LISTS" || key == "CHANNELS") {
                                viewModel.setSearchTab(key)
                            } else if (state.searchQuery.isNotBlank()) {
                                BrowserBus.open(externalSearchUrl(key, state.searchQuery.trim()))
                                navController.navigate("browser")
                            }
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        Tr.t(label),
                        color = if (selected) SayOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .height(2.dp)
                            .width(28.dp)
                            .background(if (selected) SayOrange else Color.Transparent)
                    )
                }
            }
        }
    }

    if (state.searchTab == "CHANNELS") {
        if (state.channelsLoading) {
            item { com.sayho.sayload.ui.components.SkeletonRows(4) }
        }
        items(state.channels) { channel ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        navController.navigate("playlist?url=" + android.net.Uri.encode(channel.url))
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Thumbnail(channel.thumbnail, Modifier.size(48.dp), corner = 24)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        channel.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (channel.subscribers > 0) {
                        Text(
                            formatCount(channel.subscribers) + " " + Tr.t("مشترك"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(Icons.Filled.ArrowForward, contentDescription = Tr.t("فتح القناة"), tint = SayOrange)
            }
        }
        return
    }

    if (state.searchTab == "LISTS") {
        if (state.listsLoading) {
            item { com.sayho.sayload.ui.components.SkeletonRows(5) }
        }
        items(state.lists) { entry ->
            VideoRow(entry, onOpen = {
                navController.navigate("playlist?url=" + android.net.Uri.encode(entry.url))
            }, onDownload = null)
        }
        return
    }

    // channel header
    state.channel?.let { channel ->
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            navController.navigate("playlist?url=" + android.net.Uri.encode(channel.url))
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Thumbnail(channel.thumbnail, Modifier.size(56.dp), corner = 28)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(channel.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (channel.subscribers > 0) {
                            Text(
                                formatCount(channel.subscribers) + (if (Tr.lang == "ar") " مشترك" else " subscribers"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = { navController.navigate("playlist?url=" + android.net.Uri.encode(channel.url)) },
                        colors = ButtonDefaults.buttonColors(containerColor = SayOrange, contentColor = SayNavy)
                    ) { Text(Tr.t("فتح القناة")) }
                    TextButton(onClick = viewModel::selectAllResults) { Text(Tr.t("تحديد الكل")) }
                }
            }
        }
    }

    // sort / duration chips
    item {
        LazyRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item { FilterChip(selected = state.searchSort == "RELEVANCE", onClick = { viewModel.setSearchSort("RELEVANCE") }, label = { Text(Tr.t("الأكثر صلة")) }) }
            item { FilterChip(selected = state.searchSort == "DATE", onClick = { viewModel.setSearchSort("DATE") }, label = { Text(Tr.t("الأحدث")) }) }
            item { FilterChip(selected = state.searchDuration == "ALL", onClick = { viewModel.setSearchDuration("ALL") }, label = { Text(Tr.t("كل المدد")) }) }
            item { FilterChip(selected = state.searchDuration == "SHORT", onClick = { viewModel.setSearchDuration("SHORT") }, label = { Text(Tr.t("أقل من 4 د")) }) }
            item { FilterChip(selected = state.searchDuration == "MEDIUM", onClick = { viewModel.setSearchDuration("MEDIUM") }, label = { Text(Tr.t("4-20 د")) }) }
            item { FilterChip(selected = state.searchDuration == "LONG", onClick = { viewModel.setSearchDuration("LONG") }, label = { Text(Tr.t("أكثر من 20 د")) }) }
        }
    }

    if (state.searching && state.searchResults.isEmpty()) {
        item { com.sayho.sayload.ui.components.SkeletonRows(5) }
    }

    if (state.searchResults.isNotEmpty()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!state.selectMode) {
                    TextButton(onClick = viewModel::startSelect) { Text(Tr.t("تحديد متعدد")) }
                    TextButton(onClick = viewModel::selectAllResults) { Text(Tr.t("تحديد الكل")) }
                } else {
                    Text(
                        Tr.f("المحدد %s", state.selected.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = viewModel::selectAllResults) { Text(Tr.t("الكل")) }
                        TextButton(onClick = viewModel::clearSelection) { Text(Tr.t("مسح")) }
                        Button(
                            onClick = viewModel::downloadSelected,
                            enabled = state.selected.isNotEmpty() && !state.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = SayOrange, contentColor = SayNavy)
                        ) { Text(Tr.f("تنزيل (%s)", state.selected.size)) }
                    }
                }
            }
        }
    }

    items(state.searchResults) { entry ->
        VideoRow(
            entry = entry,
            onOpen = { if (state.selectMode) viewModel.toggleSelect(entry.url) else viewModel.openEntry(entry) },
            onDownload = { viewModel.openQuick(entry) },
            selected = state.selected.contains(entry.url),
            selectMode = state.selectMode,
            onLongPress = { viewModel.toggleSelect(entry.url) },
            onPreview = { viewModel.previewStream(entry) }
        )
    }

    if (state.searchResults.isNotEmpty()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = viewModel::loadMore, enabled = !state.searching) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.searching) Tr.t("جارٍ التحليل...") else Tr.t("المزيد"))
                }
            }
        }
    }
}

@Composable
private fun LoadingRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.Center
    ) { CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp) }
}

@Composable
private fun SiteIcon(label: String, color: Color, letter: String?, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(color.copy(alpha = if (letter == null) 1f else 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (letter == null) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = null, tint = SayNavy)
            } else {
                Text(letter, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoRow(
    entry: PlaylistEntry,
    onOpen: () -> Unit,
    onDownload: (() -> Unit)?,
    selected: Boolean = false,
    selectMode: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onToggle: () -> Unit = {},
    onPreview: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "نتيجة" }
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (selectMode) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
        }
        Box {
            Thumbnail(entry.thumbnail, Modifier.size(width = 140.dp, height = 80.dp))
            if (entry.durationSec > 0) {
                Text(
                    FileNamer.formatDuration(entry.durationSec),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(entry.uploader ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val meta = listOfNotNull(
                if (entry.views > 0) formatCount(entry.views) + " " + Tr.t("مشاهدة") else null,
                if (entry.durationSec > 0) FileNamer.formatDuration(entry.durationSec) else null
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(meta, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!selectMode && onPreview != null) {
            IconButton(onClick = onPreview) {
                Icon(Icons.Filled.PlayArrow, contentDescription = Tr.t("معاينة"), tint = SayOrange)
            }
        }
        if (onDownload != null) {
            IconButton(onClick = onDownload) {
                Icon(Icons.Filled.Download, contentDescription = Tr.t("تنزيل"), tint = SayOrange)
            }
        }
    }
}
