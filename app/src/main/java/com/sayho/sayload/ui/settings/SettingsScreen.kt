package com.sayho.sayload.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.ThemeMode

@Composable
fun SettingsScreen(
    settings: Settings,
    onOpenAbout: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val engineVersion by viewModel.engineVersion.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    var showPin by remember { mutableStateOf(false) }
    var pinValue by remember { mutableStateOf("") }
    var showReset by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        if (message != null) {
            Text(
                message!!,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        GroupTitle("المظهر")
        ChipRow(
            options = listOf(ThemeMode.SYSTEM to "النظام", ThemeMode.DARK to "داكن", ThemeMode.LIGHT to "فاتح"),
            selected = settings.theme
        ) { viewModel.setTheme(it) }

        GroupTitle("أقسام الشاشة الرئيسية")
        SwitchRow("إظهار مربع البحث", settings.showSearch, viewModel::setShowSearch)
        SwitchRow("إظهار المنصات المدعومة", settings.showPlatforms, viewModel::setShowPlatforms)
        SwitchRow("إظهار الرائج الآن", settings.showTrending, viewModel::setShowTrending)
        SwitchRow("إظهار آخر التحميلات", settings.showRecent, viewModel::setShowRecent)

        GroupTitle("ترتيب أقسام الشاشة الرئيسية")
        val sectionLabels = mapOf(
            "SEARCH" to "البحث",
            "PLATFORMS" to "المنصات المدعومة",
            "TRENDING" to "الرائج الآن",
            "RECENT" to "آخر التحميلات"
        )
        settings.homeOrder.split(",").filter { it.isNotBlank() }.forEach { sectionId ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    sectionLabels[sectionId] ?: sectionId,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.moveHomeSection(sectionId, true) }) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "أعلى")
                }
                IconButton(onClick = { viewModel.moveHomeSection(sectionId, false) }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "أسفل")
                }
            }
        }

        GroupTitle("الجودة والصيغة الافتراضية")
        ChipRow(
            options = listOf("144p", "240p", "360p", "480p", "720p", "1080p", "1440p", "2160p"),
            selected = settings.defaultVideoQuality
        ) { viewModel.setVideoQuality(it) }
        ChipRow(
            options = listOf("mp4", "webm", "mkv"),
            selected = settings.videoContainer
        ) { viewModel.setVideoContainer(it) }
        ChipRow(
            options = listOf("mp3", "m4a", "aac", "opus", "ogg", "wav"),
            selected = settings.defaultAudioFormat
        ) { viewModel.setAudioFormat(it) }
        ChipRow(
            options = listOf("128", "192", "320"),
            selected = settings.defaultAudioBitrate
        ) { viewModel.setAudioBitrate(it) }

        GroupTitle("التحميلات المتزامنة")
        SliderRow(
            label = "على الواي فاي: ${settings.concurrencyWifi}",
            value = settings.concurrencyWifi.toFloat(),
            range = 1f..10f,
            steps = 8
        ) { viewModel.setConcurrencyWifi(it.toInt()) }
        SliderRow(
            label = "على بيانات الموبايل: ${settings.concurrencyMobile}",
            value = settings.concurrencyMobile.toFloat(),
            range = 1f..10f,
            steps = 8
        ) { viewModel.setConcurrencyMobile(it.toInt()) }
        SwitchRow("السماح بالتحميل على بيانات الموبايل", settings.allowMobileData) { viewModel.setAllowMobileData(it) }
        SwitchRow("التحميل على الواي فاي فقط", settings.wifiOnly) { viewModel.setWifiOnly(it) }
        SliderRow(
            label = if (settings.speedLimitKbps == 0) "حد السرعة: بدون حد" else "حد السرعة: ${settings.speedLimitKbps} ك.ب/ث",
            value = settings.speedLimitKbps.toFloat(),
            range = 0f..5000f,
            steps = 49
        ) { viewModel.setSpeedLimit(it.toInt()) }
        SliderRow(
            label = "تحذير قبل ملف أكبر من ${settings.bigFileWarnMb} م.ب على البيانات",
            value = settings.bigFileWarnMb.toFloat(),
            range = 50f..2000f,
            steps = 38
        ) { viewModel.setBigFileWarn(it.toInt()) }

        GroupTitle("القوائم والقنوات")
        ChipRow(
            options = listOf("NEWEST" to "الأحدث", "OLDEST" to "الأقدم", "VIEWS" to "الأكثر مشاهدة"),
            selected = settings.playlistSort
        ) { viewModel.setPlaylistSort(it) }
        SwitchRow("ترقيم الملفات (01، 02...) حسب الترتيب", settings.numberFiles) { viewModel.setNumberFiles(it) }

        GroupTitle("نافذة المشاركة")
        ChipRow(
            options = listOf("VIDEO" to "فيديو", "AUDIO" to "صوت"),
            selected = settings.shareDefaultTab
        ) { viewModel.setShareTab(it) }
        ChipRow(
            options = listOf("360p", "720p", "1080p", "2160p"),
            selected = settings.shareDefaultQuality
        ) { viewModel.setShareQuality(it) }
        SwitchRow("تحميل مباشر بالاختيار الافتراضي بدون عرض النافذة", settings.shareSkipSheet) { viewModel.setShareSkip(it) }

        GroupTitle("الترجمة")
        SwitchRow("تحميل الترجمة مع الفيديو", settings.downloadSubtitles) { viewModel.setSubtitles(it) }
        OutlinedTextField(
            value = settings.subtitleLang,
            onValueChange = viewModel::setSubtitleLang,
            label = { Text("لغة الترجمة (مثال: ar, en)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        GroupTitle("تسمية ملفات إنستجرام")
        ChipRow(
            options = listOf("MEDIA_ID" to "اسم المستخدم ورقم الميديا", "TITLE" to "عنوان الفيديو"),
            selected = settings.instagramNaming
        ) { viewModel.setInstagramNaming(it) }
        Text(
            "الافتراضي: username__mediaid",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        GroupTitle("مجلد الحفظ")
        ChipRow(
            options = listOf("Movies/Nazzel", "Download/Nazzel"),
            selected = settings.saveFolder
        ) { viewModel.setSaveFolder(it) }

        GroupTitle("الخصوصية والقفل")
        SwitchRow("قفل المكتبة الخاصة", settings.appLock) { viewModel.setAppLock(it) }
        if (settings.appLock) {
            OutlinedButton(
                onClick = { showPin = true },
                modifier = Modifier.padding(horizontal = 16.dp)
            ) { Text(if (settings.pinHash.isBlank()) "تعيين رمز القفل" else "تغيير رمز القفل") }
        }

        GroupTitle("محرك التحميل")
        Text(
            "إصدار المحرك: ${engineVersion ?: "غير معروف"}",
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = viewModel::updateEngine, enabled = !working) {
                Text(if (working) "جارٍ التحديث..." else "تحديث محرك التحميل")
            }
            OutlinedButton(onClick = viewModel::clearCacheAndHistory) { Text("مسح الكاش والسجل") }
        }
        SwitchRow("تحديث تلقائي للمحرك على الواي فاي", settings.autoUpdateEngine) { viewModel.setAutoUpdate(it) }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        OutlinedButton(
            onClick = {
                runCatching {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:" + ctx.packageName)
                    )
                    ctx.startActivity(intent)
                }
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text("استثناء التطبيق من توفير البطارية") }

        OutlinedButton(
            onClick = onOpenAbout,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text("حول التطبيق والمساعدة") }

        OutlinedButton(
            onClick = { showReset = true },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text("استعادة الإعدادات الافتراضية") }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text(
            "SayLoad — الإصدار 1.0.0\nتطوير sayho974",
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("استعادة الإعدادات الافتراضية") },
            text = { Text("سيتم إرجاع كل الإعدادات إلى حالتها الأصلية، بما فيها قفل المكتبة ورمز PIN. الملفات المحمّلة لن تُحذف.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetAll()
                    showReset = false
                }) { Text("استعادة") }
            },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text("إلغاء") } }
        )
    }

    if (showPin) {
        AlertDialog(
            onDismissRequest = { showPin = false },
            title = { Text("رمز قفل المكتبة") },
            text = {
                OutlinedTextField(
                    value = pinValue,
                    onValueChange = { pinValue = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setPin(pinValue)
                    showPin = false
                    pinValue = ""
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showPin = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { value ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(value) }
            )
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
    Spacer(Modifier.height(4.dp))
}
