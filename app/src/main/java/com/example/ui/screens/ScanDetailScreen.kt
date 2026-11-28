package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AccountStatus
import com.example.model.IdentifierType
import com.example.model.PlatformCategory
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import com.example.ui.components.AccountDiscoveryCard
import com.example.ui.components.SensitivityBadge
import com.example.ui.components.formatScanDate
import com.example.ui.components.sensitivityColor
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanDetailScreen(
    scan: ScanRecord,
    hasSameIdentifierHistory: Boolean,
    categoryFilter: PlatformCategory?,
    sensitivityFilter: SensitivityLevel?,
    onlyFoundFilter: Boolean,
    isAiLoading: Boolean,
    aiError: String?,
    onBack: () -> Unit,
    onCategoryFilterChange: (PlatformCategory?) -> Unit,
    onSensitivityFilterChange: (SensitivityLevel?) -> Unit,
    onOnlyFoundChange: (Boolean) -> Unit,
    onExportPdf: () -> Unit,
    onRegenerateAi: () -> Unit,
    onCompareSameIdentifier: () -> Unit,
    onDeepScanUsername: (String) -> Unit
) {
    val context = LocalContext.current
    val filteredAccounts = remember(scan.accounts, categoryFilter, sensitivityFilter, onlyFoundFilter) {
        scan.accounts.filter { acc ->
            val catOk = categoryFilter == null || acc.categoryEnum() == categoryFilter
            val sensOk = sensitivityFilter == null || acc.sensitivityEnum() == sensitivityFilter
            val foundOk = !onlyFoundFilter || acc.statusEnum() == AccountStatus.FOUND
            catOk && sensOk && foundOk
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("تقرير الفحص التفصيلي") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                // Summary Score & Metadata Header
                item {
                    val sens = scan.sensitivityEnum()
                    val sensColor = sensitivityColor(sens)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, sensColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = scan.identifier,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                    Text(
                                        text = "النوع: ${scan.identifierTypeEnum().labelAr} • اسم المستخدم: ${scan.primaryUsername}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "تاريخ الفحص: ${formatScanDate(scan)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${scan.exposureScore}/100",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = sensColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    SensitivityBadge(level = sens)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                StatMiniBox(
                                    label = "المفحوصة",
                                    value = "${scan.totalChecked}",
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniBox(
                                    label = "المكتشفة",
                                    value = "${scan.foundCount}",
                                    modifier = Modifier.weight(1f)
                                )
                                StatMiniBox(
                                    label = "تتطلب تحققاً",
                                    value = "${scan.verifyCount}",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onExportPdf,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = "تصدير PDF",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تصدير PDF", maxLines = 1)
                                }

                                if (hasSameIdentifierHistory) {
                                    OutlinedButton(
                                        onClick = onCompareSameIdentifier,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("compare_from_detail_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CompareArrows,
                                            contentDescription = "مقارنة",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("مقارنة التطور", maxLines = 1)
                                    }
                                }
                            }

                            if (scan.identifierTypeEnum() == IdentifierType.EMAIL && scan.primaryUsername.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { onDeepScanUsername(scan.primaryUsername) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("deep_scan_username_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "فحص موسع",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("فحص موسع للمعرّف (${scan.primaryUsername}) عبر 19 منصة")
                                }
                            }
                        }
                    }
                }

                // Gemini AI Privacy Analysis Card
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "توصيات الذكاء الاصطناعي",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "تحليل الخصوصية بالذكاء الاصطناعي",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                IconButton(
                                    onClick = onRegenerateAi,
                                    enabled = !isAiLoading,
                                    modifier = Modifier.testTag("regenerate_ai_button")
                                ) {
                                    if (isAiLoading) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "تحديث التحليل"
                                        )
                                    }
                                }
                            }

                            if (!aiError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = aiError,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            if (scan.aiSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = scan.aiSummary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else if (!isAiLoading) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "اضغط على أيقونة التحديث للحصول على تحليل وتوصيات خصوصية مخصصة عبر Gemini.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (scan.aiPatterns.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "الأنماط المرصودة:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = scan.aiPatterns,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            if (scan.aiRecommendations.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "توصيات مخصصة لتعزيز الخصوصية:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                scan.aiRecommendations.forEachIndexed { idx, rec ->
                                    Text(
                                        text = "${idx + 1}. $rec",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Filters Section (Platform Category + Sensitivity Level + Found Only)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "تصفية الحسابات حسب المنصة أو مستوى الحساسية",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = categoryFilter == null,
                                onClick = { onCategoryFilterChange(null) },
                                label = { Text("كل المنصات") }
                            )
                            PlatformCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = {
                                        onCategoryFilterChange(if (categoryFilter == cat) null else cat)
                                    },
                                    label = { Text(cat.labelAr) },
                                    modifier = Modifier.testTag("filter_cat_${cat.name}")
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = onlyFoundFilter,
                                onClick = { onOnlyFoundChange(!onlyFoundFilter) },
                                label = { Text("المكتشفة فقط") },
                                modifier = Modifier.testTag("filter_only_found")
                            )
                            FilterChip(
                                selected = sensitivityFilter == null,
                                onClick = { onSensitivityFilterChange(null) },
                                label = { Text("كل الحساسيات") }
                            )
                            SensitivityLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = sensitivityFilter == level,
                                    onClick = {
                                        onSensitivityFilterChange(if (sensitivityFilter == level) null else level)
                                    },
                                    label = { Text(level.labelAr) },
                                    modifier = Modifier.testTag("filter_sens_${level.name}")
                                )
                            }
                        }
                    }
                }

                if (filteredAccounts.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "لا توجد منصات مطابقة للفلاتر المختارة.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredAccounts, key = { "${it.platform}_${it.username}" }) { account ->
                        AccountDiscoveryCard(account = account)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
