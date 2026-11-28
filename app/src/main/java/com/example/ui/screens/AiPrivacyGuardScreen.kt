package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AccountStatus
import com.example.model.ScanRecord
import com.example.ui.components.SensitivityBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.AiGuardState
import com.example.viewmodel.UiState

private data class RepeatedAccountCluster(
    val username: String,
    val platforms: List<String>,
    val identifiers: List<String>,
    val totalOccurrences: Int
)

@Composable
fun AiPrivacyGuardScreen(
    scansState: UiState<List<ScanRecord>>,
    aiGuardState: AiGuardState,
    onCheckPostText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var draftText by rememberSaveable { mutableStateOf("") }
    val scans = (scansState as? UiState.Success)?.data.orEmpty()

    // Extract all discovered accounts & their usernames across scans
    val discoveredAccountsWithParent = remember(scans) {
        scans.flatMap { scan ->
            scan.accounts
                .filter { it.statusEnum() == AccountStatus.FOUND }
                .map { acc -> acc to scan }
        }
    }

    // Detect duplicate/repeated usernames across platforms & across phone/email/username scans
    val duplicateClusters = remember(discoveredAccountsWithParent) {
        discoveredAccountsWithParent
            .filter { it.first.username.isNotBlank() }
            .groupBy { it.first.username.removePrefix("@").removePrefix("u/").lowercase() }
            .map { (normalizedUser, pairs) ->
                RepeatedAccountCluster(
                    username = normalizedUser,
                    platforms = pairs.map { it.first.platform }.distinct(),
                    identifiers = pairs.map { "${it.second.identifier} (${it.second.identifierTypeEnum().labelAr})" }.distinct(),
                    totalOccurrences = pairs.size
                )
            }
            .filter { it.platforms.size >= 2 || it.totalOccurrences >= 2 }
            .sortedByDescending { it.platforms.size * 10 + it.totalOccurrences }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "وحدة الذكاء الاصطناعي وحارس الخصوصية",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "تحليل أسماء المستخدمين، رصد تكرار الحسابات لنفس المعرّف، وفحص المنشورات قبل النشر",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Pre-Share Privacy Guard (Gemini 3.8 Flash)
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "فاحص الخصوصية للمنشورات والمشاركات",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "الصق نص منشور أو نبذة أو مشاركة مع الأصدقاء ليكشف Gemini أي بيانات شخصية حساسة قبل نشرها.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            label = { Text("نص المنشور أو الرسالة المراد فحصها") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("privacy_guard_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { onCheckPostText(draftText) },
                            enabled = aiGuardState !is AiGuardState.Loading && draftText.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("privacy_guard_submit")
                        ) {
                            if (aiGuardState is AiGuardState.Loading) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري التحليل عبر Gemini...")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("تحليل مخاطر الخصوصية")
                            }
                        }

                        when (aiGuardState) {
                            is AiGuardState.Error -> {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = aiGuardState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            is AiGuardState.Success -> {
                                val res = aiGuardState.result
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "نتيجة فحص الخصوصية",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            SensitivityBadge(level = res.riskLevel)
                                        }
                                        if (res.findings.isNotEmpty()) {
                                            Text(
                                                text = "مخاطر مرصودة:",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            res.findings.forEach { f ->
                                                Text("• $f", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                        if (res.saferRewrite.isNotBlank()) {
                                            Text(
                                                text = "صياغة بديلة أكثر أماناً:",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(res.saferRewrite, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (res.recommendations.isNotEmpty()) {
                                            Text(
                                                text = "توصيات:",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            res.recommendations.forEach { r ->
                                                Text("• $r", style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }

            // Duplicate / Repeated Accounts Section
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "تكرار الحسابات المكررة لنفس المعرّف",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            if (duplicateClusters.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لم يتم رصد تكرار لأسماء المستخدمين عبر منصات متعددة حتى الآن. أجرِ فحصاً لاكتشاف التكرارات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(duplicateClusters, key = { it.username }) { cluster ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.AlternateEmail,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cluster.username,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "تكرر ${cluster.totalOccurrences} مرات",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "المنصات المرتبطة: ${cluster.platforms.joinToString(" • ")}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "المعرّفات المفحوصة: ${cluster.identifiers.joinToString("، ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Discovered Social Accounts & Usernames List
            item {
                Text(
                    text = "قائمة الحسابات المكتشفة وأسماء المستخدمين (${discoveredAccountsWithParent.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (discoveredAccountsWithParent.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ستظهر هنا أسماء المستخدمين المرتبطة بكل منصة فور إتمام أول فحص.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(discoveredAccountsWithParent, key = { "${it.second.id}_${it.first.platform}_${it.first.username}" }) { (acc, parent) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${acc.platform}: ${acc.username}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "مرتبط بالمعرّف: ${parent.identifier} (${parent.identifierTypeEnum().labelAr})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SensitivityBadge(level = acc.sensitivityEnum())
                        }
                    }
                }
            }
        }
    }
}
