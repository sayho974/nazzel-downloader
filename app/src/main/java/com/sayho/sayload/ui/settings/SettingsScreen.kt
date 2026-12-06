package com.sayho.sayload.ui.settings

import com.sayho.sayload.i18n.Tr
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
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: Settings,
    onOpenAbout: () -> Unit = {},
    onOpenLog: () -> Unit = {},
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

        GroupTitle(Tr.t("اللغة"))
        ChipRow(
            options = listOf("ar" to "العربية", "en" to "English"),
            selected = settings.language
        ) { viewModel.setLanguage(it) }

        GroupTitle(Tr.t("المظهر"))
        ChipRow(
            options = listOf(ThemeMode.SYSTEM to Tr.t("النظام"), ThemeMode.DARK to Tr.t("داكن"), ThemeMode.LIGHT to Tr.t("فاتح")),
            selected = settings.theme
        ) { viewModel.setTheme(it) }

        GroupTitle(Tr.t("أقسام الشاشة الرئيسية"))
        SwitchRow(Tr.t("إظهار مربع البحث"), settings.showSearch, viewModel::setShowSearch)
        SwitchRow(Tr.t("إظهار المنصات المدعومة"), settings.showPlatforms, viewModel::setShowPlatforms)
        SwitchRow(Tr.t("إظهار الرائج الآن"), settings.showTrending, viewModel::setShowTrending)
        SwitchRow(Tr.t("إظهار قسم الموسيقى"), settings.showMusic, viewModel::setShowMusic)
        SwitchRow(Tr.t("إظهار ما شوهد مؤخراً"), settings.showWatched, viewModel::setShowWatched)
        SwitchRow(Tr.t("إظهار آخر التحميلات"), settings.showRecent, viewModel::setShowRecent)

        GroupTitle(Tr.t("ترتيب أقسام الشاشة الرئيسية"))
        val sectionLabels = mapOf(
            "SEARCH" to Tr.t("البحث"),
            "PLATFORMS" to Tr.t("المنصات المدعومة"),
            "TRENDING" to Tr.t("الرائج الآن"),
            "MUSIC" to Tr.t("الموسيقى"),
            "WATCHED" to Tr.t("شوهد مؤخراً"),
            "RECENT" to Tr.t("آخر التحميلات")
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
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = Tr.t("أعلى"))
                }
                IconButton(onClick = { viewModel.moveHomeSection(sectionId, false) }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = Tr.t("أسفل"))
                }
            }
        }

        GroupTitle(Tr.t("المنصات في الشاشة الرئيسية"))
        val hiddenPlatforms = settings.hiddenPlatforms.split(",").filter { it.isNotBlank() }.toSet()
        val platformOrder = (settings.platformOrder.split(",").filter { it.isNotBlank() } +
            com.sayho.sayload.ui.home.defaultPlatforms.map { it.name }.filter {
                it !in settings.platformOrder.split(",")
            })
        platformOrder.forEach { platformName ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Tr.t(platformName),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.movePlatform(platformName, true) }) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = Tr.t("أعلى"))
                }
                IconButton(onClick = { viewModel.movePlatform(platformName, false) }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = Tr.t("أسفل"))
                }
                Switch(
                    checked = platformName !in hiddenPlatforms,
                    onCheckedChange = { viewModel.togglePlatform(platformName) }
                )
            }
        }

        GroupTitle(Tr.t("الجودة والصيغة الافتراضية"))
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

        GroupTitle(Tr.t("التحميلات المتزامنة"))
        SliderRow(
            label = Tr.f("على الواي فاي: %s", settings.concurrencyWifi),
            value = settings.concurrencyWifi.toFloat(),
            range = 1f..10f,
            steps = 8
        ) { viewModel.setConcurrencyWifi(it.toInt()) }
        SliderRow(
            label = Tr.f("على بيانات الموبايل: %s", settings.concurrencyMobile),
            value = settings.concurrencyMobile.toFloat(),
            range = 1f..10f,
            steps = 8
        ) { viewModel.setConcurrencyMobile(it.toInt()) }
        SwitchRow(Tr.t("السماح بالتحميل على بيانات الموبايل"), settings.allowMobileData) { viewModel.setAllowMobileData(it) }
        SwitchRow(Tr.t("التحميل على الواي فاي فقط"), settings.wifiOnly) { viewModel.setWifiOnly(it) }
        SliderRow(
            label = if (settings.speedLimitKbps == 0) Tr.t("حد السرعة: بدون حد") else Tr.f("حد السرعة: %s ك.ب/ث", settings.speedLimitKbps),
            value = settings.speedLimitKbps.toFloat(),
            range = 0f..5000f,
            steps = 49
        ) { viewModel.setSpeedLimit(it.toInt()) }
        SliderRow(
            label = Tr.f("تحذير قبل ملف أكبر من %s م.ب على البيانات", settings.bigFileWarnMb),
            value = settings.bigFileWarnMb.toFloat(),
            range = 50f..2000f,
            steps = 38
        ) { viewModel.setBigFileWarn(it.toInt()) }

        GroupTitle(Tr.t("القوائم والقنوات"))
        ChipRow(
            options = listOf("NEWEST" to Tr.t("الأحدث"), "OLDEST" to Tr.t("الأقدم"), "VIEWS" to Tr.t("الأكثر مشاهدة")),
            selected = settings.playlistSort
        ) { viewModel.setPlaylistSort(it) }
        SwitchRow(Tr.t("ترقيم الملفات (01، 02...) حسب الترتيب"), settings.numberFiles) { viewModel.setNumberFiles(it) }

        GroupTitle(Tr.t("نافذة المشاركة"))
        ChipRow(
            options = listOf("VIDEO" to Tr.t("فيديو"), "AUDIO" to Tr.t("صوت")),
            selected = settings.shareDefaultTab
        ) { viewModel.setShareTab(it) }
        ChipRow(
            options = listOf("360p", "720p", "1080p", "2160p"),
            selected = settings.shareDefaultQuality
        ) { viewModel.setShareQuality(it) }
        SwitchRow(Tr.t("تحميل مباشر بالاختيار الافتراضي بدون عرض النافذة"), settings.shareSkipSheet) { viewModel.setShareSkip(it) }

        GroupTitle(Tr.t("الترجمة"))
        SwitchRow(Tr.t("تحميل الترجمة مع الفيديو"), settings.downloadSubtitles) { viewModel.setSubtitles(it) }
        OutlinedTextField(
            value = settings.subtitleLang,
            onValueChange = viewModel::setSubtitleLang,
            label = { Text(Tr.t("لغة الترجمة (مثال: ar, en)")) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        GroupTitle(Tr.t("تسمية ملفات إنستجرام"))
        ChipRow(
            options = listOf("MEDIA_ID" to Tr.t("اسم المستخدم ورقم الميديا"), "TITLE" to Tr.t("عنوان الفيديو")),
            selected = settings.instagramNaming
        ) { viewModel.setInstagramNaming(it) }
        Text(
            Tr.t("الافتراضي: username__mediaid"),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        GroupTitle(Tr.t("مجلد الحفظ"))
        ChipRow(
            options = listOf("Movies/Nazzel", "Download/Nazzel"),
            selected = settings.saveFolder
        ) { viewModel.setSaveFolder(it) }

        GroupTitle(Tr.t("الخصوصية والقفل"))
        SwitchRow(Tr.t("قفل المكتبة الخاصة"), settings.appLock) { viewModel.setAppLock(it) }
        if (settings.appLock) {
            OutlinedButton(
                onClick = { showPin = true },
                modifier = Modifier.padding(horizontal = 16.dp)
            ) { Text(if (settings.pinHash.isBlank()) Tr.t("تعيين رمز القفل") else Tr.t("تغيير رمز القفل")) }
        }
        SwitchRow(Tr.t("فتح المكتبة الخاصة بالبصمة"), settings.biometricUnlock) { viewModel.setBiometricUnlock(it) }
        SwitchRow(Tr.t("القفل تلقائياً عند مغادرة التطبيق"), settings.autoLockOnLeave) { viewModel.setAutoLockOnLeave(it) }

        GroupTitle(Tr.t("محرك التحميل"))
        Text(
            Tr.f("إصدار المحرك: %s", engineVersion ?: Tr.t("غير معروف")),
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
            OutlinedButton(onClick = viewModel::clearCacheAndHistory) { Text(Tr.t("مسح الكاش والسجل")) }
        }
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
        ) { Text(Tr.t("استثناء التطبيق من توفير البطارية")) }

        OutlinedButton(
            onClick = onOpenLog,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(Tr.t("سجل التشخيص والاختبار")) }

        OutlinedButton(
            onClick = onOpenAbout,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(Tr.t("حول التطبيق والمساعدة")) }

        OutlinedButton(
            onClick = { showReset = true },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(Tr.t("استعادة الإعدادات الافتراضية")) }

        GroupTitle(Tr.t("التحديثات"))
        UpdateRow()

        GroupTitle(Tr.t("تقرير الأعطال"))
        CrashReportRow()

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
            title = { Text(Tr.t("استعادة الإعدادات الافتراضية")) },
            text = { Text(Tr.t("سيتم إرجاع كل الإعدادات إلى حالتها الأصلية، بما فيها قفل المكتبة ورمز PIN. الملفات المحمّلة لن تُحذف.")) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetAll()
                    showReset = false
                }) { Text(Tr.t("استعادة")) }
            },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text(Tr.t("إلغاء")) } }
        )
    }

    if (showPin) {
        AlertDialog(
            onDismissRequest = { showPin = false },
            title = { Text(Tr.t("رمز قفل المكتبة")) },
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
                }) { Text(Tr.t("حفظ")) }
            },
            dismissButton = { TextButton(onClick = { showPin = false }) { Text(Tr.t("إلغاء")) } }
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

@Composable
private fun UpdateRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(Tr.t("التحقق من التحديثات"), style = MaterialTheme.typography.bodyMedium)
            Text(
                status ?: Tr.f("الإصدار الحالي %s", com.sayho.sayload.data.UpdateChecker.currentVersion(context)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                status = Tr.t("جارٍ التحقق...")
                scope.launch {
                    val info = com.sayho.sayload.data.UpdateChecker.check(context, force = true)
                    busy = false
                    status = if (info != null) Tr.f("يتوفر إصدار %s", info.version) else Tr.t("أنت على أحدث إصدار")
                }
            }
        ) { Text(Tr.t("تحقق")) }
    }
}

@Composable
private fun CrashReportRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var report by remember { mutableStateOf(com.sayho.sayload.data.CrashReporter.pending(context)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(Tr.t("تقرير الأعطال"), style = MaterialTheme.typography.bodyMedium)
        Text(
            if (report != null) Tr.t("يوجد تقرير عطل محفوظ من آخر مرة. أرسله لنصلح المشكلة.") else Tr.t("لا يوجد تقرير عطل محفوظ."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (report != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val text = report ?: return@OutlinedButton
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "SayLoad crash report")
                        putExtra(android.content.Intent.EXTRA_TEXT, text)
                    }
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(intent, Tr.t("إرسال التقرير")))
                    }
                }) { Text(Tr.t("إرسال التقرير")) }
                OutlinedButton(onClick = {
                    com.sayho.sayload.data.CrashReporter.clear(context)
                    report = null
                }) { Text(Tr.t("حذف")) }
            }
        }
    }
}
