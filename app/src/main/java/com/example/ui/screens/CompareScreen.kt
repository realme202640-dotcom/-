package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DiscoveredAccount
import com.example.model.ExposureComparison
import com.example.model.ScanRecord
import com.example.ui.components.AccountDiscoveryCard
import com.example.ui.components.formatScanDate
import com.example.ui.theme.RiskCritical
import com.example.ui.theme.RiskLow
import com.example.ui.theme.SapphireBlue
import com.example.viewmodel.UiState

private enum class DiffFilter(val labelAr: String) {
    ALL("الكل"),
    NEWLY_EXPOSED("ظهرت حديثاً"),
    RESOLVED("اختفت"),
    PERSISTENT("مستمرة")
}

@Composable
fun CompareScreen(
    scansState: UiState<List<ScanRecord>>,
    selectedOlderId: String?,
    selectedNewerId: String?,
    onSelectPair: (String, String) -> Unit,
    buildComparison: (ScanRecord, ScanRecord) -> ExposureComparison,
    modifier: Modifier = Modifier
) {
    val allScans = (scansState as? UiState.Success)?.data.orEmpty()

    // Group identifiers that have 2+ scans first for same-identifier evolution tracking
    val multiScanIdentifiers = remember(allScans) {
        allScans.groupBy { it.identifier.lowercase() }
            .filter { it.value.size >= 2 }
            .keys
            .toList()
    }

    var selectedIdentifierKey by remember(allScans, multiScanIdentifiers) {
        mutableStateOf(multiScanIdentifiers.firstOrNull())
    }

    val candidateScans = remember(allScans, selectedIdentifierKey) {
        if (selectedIdentifierKey != null) {
            allScans.filter { it.identifier.equals(selectedIdentifierKey, ignoreCase = true) }
        } else {
            allScans
        }
    }

    val newerScan = remember(candidateScans, selectedNewerId) {
        candidateScans.firstOrNull { it.id == selectedNewerId } ?: candidateScans.firstOrNull()
    }
    val olderScan = remember(candidateScans, selectedOlderId, newerScan) {
        candidateScans.firstOrNull { it.id == selectedOlderId && it.id != newerScan?.id }
            ?: candidateScans.drop(1).firstOrNull()
    }

    var diffFilter by remember { mutableStateOf(DiffFilter.ALL) }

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
                        text = "مقارنة الفحوصات وتطور التعرض",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "اختر فحصين لنفس المعرّف لمتابعة التغيرات عبر الزمن برسوم بيانية تفاعلية",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (allScans.size < 2) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CompareArrows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "يتطلب وضع المقارنة إجراء فحصين على الأقل (يفضّل لنفس المعرّف) لعرض تطور التعرض الرقمي.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Identifier group selector
                if (multiScanIdentifiers.isNotEmpty()) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            multiScanIdentifiers.forEach { key ->
                                FilterChip(
                                    selected = selectedIdentifierKey == key,
                                    onClick = { selectedIdentifierKey = key },
                                    label = { Text(key) }
                                )
                            }
                            FilterChip(
                                selected = selectedIdentifierKey == null,
                                onClick = { selectedIdentifierKey = null },
                                label = { Text("جميع الفحوصات") }
                            )
                        }
                    }
                }

                // Pair Pickers
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            ScanDropdownSelector(
                                label = "الفحص الأقدم (المرجعي)",
                                selected = olderScan,
                                options = candidateScans,
                                onSelect = { picked ->
                                    if (newerScan != null) onSelectPair(picked.id, newerScan.id)
                                }
                            )
                            ScanDropdownSelector(
                                label = "الفحص الأحدث (الحالي)",
                                selected = newerScan,
                                options = candidateScans,
                                onSelect = { picked ->
                                    if (olderScan != null) onSelectPair(olderScan.id, picked.id)
                                }
                            )
                        }
                    }
                }

                if (olderScan != null && newerScan != null) {
                    val comparison = buildComparison(olderScan, newerScan)

                    // Interactive Dual-Bar Comparison Chart
                    item {
                        InteractiveComparisonChart(comparison = comparison)
                    }

                    // Delta Cards
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DeltaMetricCard(
                                title = "تغيّر درجة التعرض",
                                delta = comparison.scoreDelta,
                                suffix = " نقطة",
                                modifier = Modifier.weight(1f)
                            )
                            DeltaMetricCard(
                                title = "تغيّر الحسابات المكتشفة",
                                delta = comparison.foundDelta,
                                suffix = " حساب",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Diff Filters
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            DiffFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = diffFilter == f,
                                    onClick = { diffFilter = f },
                                    label = { Text(f.labelAr) },
                                    modifier = Modifier.testTag("compare_filter_${f.name}")
                                )
                            }
                        }
                    }

                    val shownAccounts: List<Pair<String, DiscoveredAccount>> = when (diffFilter) {
                        DiffFilter.ALL ->
                            comparison.newlyExposedPlatforms.map { "ظهرت حديثاً" to it } +
                                comparison.resolvedPlatforms.map { "اختفت" to it } +
                                comparison.persistentPlatforms.map { "مستمرة" to it }
                        DiffFilter.NEWLY_EXPOSED -> comparison.newlyExposedPlatforms.map { "ظهرت حديثاً" to it }
                        DiffFilter.RESOLVED -> comparison.resolvedPlatforms.map { "اختفت" to it }
                        DiffFilter.PERSISTENT -> comparison.persistentPlatforms.map { "مستمرة" to it }
                    }

                    if (shownAccounts.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "لا توجد فروقات مسجلة في هذا التصنيف بين الفحصين المختارين.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(shownAccounts, key = { "${it.first}_${it.second.platform}_${it.second.username}" }) { (tag, acc) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (tag) {
                                        "ظهرت حديثاً" -> RiskCritical
                                        "اختفت" -> RiskLow
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                                AccountDiscoveryCard(account = acc)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanDropdownSelector(
    label: String,
    selected: ScanRecord?,
    options: List<ScanRecord>,
    onSelect: (ScanRecord) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = selected?.let { "${it.identifier} • ${formatScanDate(it)} (${it.exposureScore}/100)" }
                        ?: "اختر فحصاً",
                    modifier = Modifier.weight(1f)
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text("${option.identifier} | ${formatScanDate(option)} | ${option.exposureScore}/100")
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveComparisonChart(comparison: ExposureComparison) {
    val metrics = remember(comparison) {
        listOf(
            Triple("درجة التعرض", comparison.olderScan.exposureScore.toFloat(), comparison.newerScan.exposureScore.toFloat()),
            Triple("حسابات مكتشفة", comparison.olderScan.foundCount.toFloat() * 10f, comparison.newerScan.foundCount.toFloat() * 10f),
            Triple("حسابات عالية الخطورة", comparison.highRiskOlderCount.toFloat() * 15f, comparison.highRiskNewerCount.toFloat() * 15f)
        )
    }
    var selectedMetricIndex by remember { mutableIntStateOf(0) }
    val olderColor = SapphireBlue
    val newerColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "رسم بياني تفاعلي لمقارنة المؤشرات",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "الأزرق: الفحص الأقدم | الفيروزي: الفحص الأحدث (اضغط للتفاصيل)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .pointerInput(metrics) {
                        detectTapGestures { offset ->
                            val slotW = size.width / metrics.size.toFloat()
                            selectedMetricIndex = (offset.x / slotW).toInt().coerceIn(0, metrics.size - 1)
                        }
                    }
                    .testTag("compare_interactive_chart")
            ) {
                val maxVal = 100f
                val slotW = size.width / metrics.size.toFloat()
                val barW = (slotW * 0.24f).coerceAtMost(32.dp.toPx())
                val chartH = size.height - 16.dp.toPx()

                listOf(0.25f, 0.5f, 0.75f, 1f).forEach { f ->
                    val y = chartH * (1f - f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }

                metrics.forEachIndexed { idx, (_, oldV, newV) ->
                    val centerX = idx * slotW + slotW / 2f
                    val oldH = (oldV.coerceIn(4f, maxVal) / maxVal) * chartH
                    val newH = (newV.coerceIn(4f, maxVal) / maxVal) * chartH

                    if (idx == selectedMetricIndex) {
                        drawRoundRect(
                            color = newerColor.copy(alpha = 0.12f),
                            topLeft = Offset(idx * slotW + 6.dp.toPx(), 0f),
                            size = Size(slotW - 12.dp.toPx(), chartH),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                        )
                    }

                    drawRoundRect(
                        color = olderColor,
                        topLeft = Offset(centerX - barW - 4.dp.toPx(), chartH - oldH),
                        size = Size(barW, oldH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = newerColor,
                        topLeft = Offset(centerX + 4.dp.toPx(), chartH - newH),
                        size = Size(barW, newH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            val detailText = when (selectedMetricIndex) {
                0 -> "درجة التعرض: من ${comparison.olderScan.exposureScore} إلى ${comparison.newerScan.exposureScore}"
                1 -> "الحسابات المكتشفة: من ${comparison.olderScan.foundCount} إلى ${comparison.newerScan.foundCount}"
                else -> "الحسابات عالية الخطورة: من ${comparison.highRiskOlderCount} إلى ${comparison.highRiskNewerCount}"
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun DeltaMetricCard(
    title: String,
    delta: Int,
    suffix: String,
    modifier: Modifier = Modifier
) {
    val isIncrease = delta > 0
    val color = when {
        delta > 0 -> RiskCritical
        delta < 0 -> RiskLow
        else -> MaterialTheme.colorScheme.primary
    }
    val sign = if (delta > 0) "+" else ""
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isIncrease) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "$sign$delta$suffix",
                    style = MaterialTheme.typography.titleLarge,
                    color = color
                )
            }
        }
    }
}
