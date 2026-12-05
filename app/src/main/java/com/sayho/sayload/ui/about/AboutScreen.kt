package com.sayho.sayload.ui.about

import com.sayho.sayload.i18n.Tr
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.ui.settings.SettingsViewModel

private const val REPO_URL = "https://github.com/sayho974/nazzel-downloader"
private const val ISSUES_URL = "https://github.com/sayho974/nazzel-downloader/issues"
private const val RELEASES_URL = "https://github.com/sayho974/nazzel-downloader/releases/tag/latest"

@Composable
fun AboutScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val engineVersion by viewModel.engineVersion.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("SayLoad", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            Tr.f("الإصدار 1.0.13 (14) • محرك التحميل %s", engineVersion),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(
            Tr.t("تطبيق تحميل فيديو وصوت من الشبكات الاجتماعية، يعمل بمحرك yt-dlp مع واجهة عربية كاملة."),
            style = MaterialTheme.typography.bodyMedium
        )

        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        Text(Tr.t("المساعدة السريعة"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        listOf(
            Tr.t("الصق رابط الفيديو في الشاشة الرئيسية ثم اضغط تحليل، واختر الجودة ثم تحميل."),
            Tr.t("من أي تطبيق آخر: شارك الرابط واختر SayLoad ليبدأ التحليل مباشرة."),
            Tr.t("يمكن جدولة التحميل على الواي فاي أو أثناء الشحن من نافذة التحليل."),
            Tr.t("المكتبة الخاصة محمية برمز PIN، وملفاتها مشفّرة داخل التطبيق."),
            Tr.t("بعض المواقع المحمية بحقوق رقمية أو الحسابات الخاصة لا تُدعم، وهذا مقصود.")
        ).forEach { line ->
            Row(Modifier.fillMaxWidth()) {
                Text("•  ", style = MaterialTheme.typography.bodyMedium)
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(4.dp))
        }

        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        Text(Tr.t("الروابط"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Button(onClick = { open(RELEASES_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(Tr.t("أحدث إصدار"))
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { open(ISSUES_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(Tr.t("إرسال ملاحظة أو مشكلة"))
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { open(REPO_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(Tr.t("الشيفرة المصدرية"))
        }

        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        Text(
            Tr.t("يعتمد التطبيق على yt-dlp و FFmpeg و Media3 و Jetpack Compose، وكلها مفتوحة المصدر بتراخيصها الأصلية."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            Tr.t("تطوير sayho974"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
    }
}
