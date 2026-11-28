package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AccountStatus
import com.example.model.IdentifierType
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import com.example.model.detectIdentifierType
import com.example.ui.components.AiSearchAssistCard
import com.example.ui.components.DigitalSafetyTrendChart
import com.example.ui.components.InteractiveExposureChart
import com.example.ui.components.SafeBrowsingSimulationCard
import com.example.ui.components.SensitivityBadge
import com.example.ui.components.formatScanDate
import com.example.ui.components.sensitivityColor
import com.example.viewmodel.AiSearchAssistState
import com.example.viewmodel.SafeBrowsingSimState
import com.example.viewmodel.ScanProgressState
import com.example.viewmodel.UiState

@Composable
fun HomeScannerScreen(
    scansState: UiState<List<ScanRecord>>,
    scanProgress: ScanProgressState,
    safeBrowsingState: SafeBrowsingSimState,
    aiSearchAssistState: AiSearchAssistState,
    userEmail: String?,
    onStartScan: (String, IdentifierType) -> Unit,
    onRequestAiSearchAssist: (String, IdentifierType) -> Unit,
    onClearAiSearchAssist: () -> Unit,
    onOpenScanDetail: (ScanRecord) -> Unit,
    onToggleSafeBrowsing: (List<ScanRecord>) -> Unit,
    onTogglePlatformHardening: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var identifierInput by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf(IdentifierType.USERNAME) }
    var autoDetectedLabel by rememberSaveable { mutableStateOf<String?>(null) }

    val scans = (scansState as? UiState.Success)?.data.orEmpty()
    val latestScan = scans.firstOrNull()
    val recentQuickTargets = remember(scans) {
        scans.distinctBy { it.identifier.lowercase() }.take(3)
    }

    // Real-time discovered accounts across latest scans grouped/sorted by sensitivity
    val activeAccounts = remember(scans) {
        scans.flatMap { scan ->
            scan.accounts
                .filter { it.statusEnum() == AccountStatus.FOUND }
                .map { it to scan }
        }
            .distinctBy { "${it.first.platform}:${it.first.username}" }
            .sortedByDescending { it.first.sensitivityEnum().rank }
            .take(10)
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            item {
                // Hero Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_footprint_hero),
                        contentDescription = "رادار البصمة الرقمية",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
                                    )
                                )
                            )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "محرك الفحص الرقمي",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = userEmail ?: "جلسة محمية",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "فحص مباشر عبر واجهات المنصات العامة الرسمية",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "تسجيل الخروج",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            item {
                // Live Scanner Input Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "بدء فحص حقيقي جديد",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IdentifierType.entries.forEach { type ->
                                val icon = when (type) {
                                    IdentifierType.USERNAME -> Icons.Default.AlternateEmail
                                    IdentifierType.EMAIL -> Icons.Default.Email
                                    IdentifierType.PHONE -> Icons.Default.Phone
                                }
                                FilterChip(
                                    selected = selectedType == type,
                                    onClick = {
                                        selectedType = type
                                        autoDetectedLabel = null
                                    },
                                    label = { Text(type.labelAr, maxLines = 1) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = type.labelAr,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("type_chip_${type.name}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val placeholder = when (selectedType) {
                            IdentifierType.USERNAME -> "مثال: octocat"
                            IdentifierType.EMAIL -> "مثال: name@example.com"
                            IdentifierType.PHONE -> "مثال: +966500000000"
                        }

                        OutlinedTextField(
                            value = identifierInput,
                            onValueChange = { newText ->
                                identifierInput = newText
                                val detected = detectIdentifierType(newText)
                                if (detected != null) {
                                    selectedType = detected
                                    autoDetectedLabel = detected.labelAr
                                } else {
                                    autoDetectedLabel = null
                                }
                            },
                            label = { Text("أدخل ${selectedType.labelAr} (التعرف التلقائي مفعل)") },
                            placeholder = { Text(placeholder) },
                            singleLine = true,
                            trailingIcon = {
                                if (identifierInput.isEmpty()) {
                                    IconButton(
                                        onClick = {
                                            val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                            if (clip.isNotBlank()) {
                                                identifierInput = clip
                                                val detected = detectIdentifierType(clip)
                                                if (detected != null) {
                                                    selectedType = detected
                                                    autoDetectedLabel = detected.labelAr
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("paste_identifier_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentPaste,
                                            contentDescription = "لصق من الحافظة"
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            identifierInput = ""
                                            autoDetectedLabel = null
                                            onClearAiSearchAssist()
                                        },
                                        modifier = Modifier.testTag("clear_identifier_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "مسح النص"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("identifier_input")
                        )

                        if (autoDetectedLabel != null && identifierInput.isNotBlank()) {
                            Text(
                                text = "تم التعرف تلقائياً على النوع: $autoDetectedLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        // One-tap quick shortcuts (Signed-in email + Recent identifiers)
                        if (!userEmail.isNullOrBlank() || recentQuickTargets.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                if (!userEmail.isNullOrBlank()) {
                                    AssistChip(
                                        onClick = {
                                            identifierInput = userEmail
                                            selectedType = IdentifierType.EMAIL
                                            autoDetectedLabel = IdentifierType.EMAIL.labelAr
                                            onStartScan(userEmail, IdentifierType.EMAIL)
                                        },
                                        label = { Text("فحص بريدي فوراً", maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Email,
                                                contentDescription = "فحص بريدي",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("quick_scan_my_email")
                                    )
                                }
                                recentQuickTargets.forEach { rec ->
                                    AssistChip(
                                        onClick = {
                                            identifierInput = rec.identifier
                                            selectedType = rec.identifierTypeEnum()
                                            autoDetectedLabel = null
                                            onRequestAiSearchAssist(rec.identifier, rec.identifierTypeEnum())
                                        },
                                        label = { Text(rec.identifier, maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = scanProgress.errorMessage != null) {
                            Text(
                                text = scanProgress.errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        AnimatedVisibility(visible = scanProgress.isScanning) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                val fraction = if (scanProgress.total > 0) {
                                    scanProgress.completed.toFloat() / scanProgress.total.toFloat()
                                } else 0f
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "جاري فحص ${scanProgress.currentPlatform} (${scanProgress.completed}/${scanProgress.total})...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = { onStartScan(identifierInput, selectedType) },
                            enabled = !scanProgress.isScanning,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("start_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (scanProgress.isScanning) "جاري الفحص المباشر..." else "فحص البصمة الرقمية الآن",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { onRequestAiSearchAssist(identifierInput, selectedType) },
                            enabled = !scanProgress.isScanning && aiSearchAssistState !is AiSearchAssistState.Loading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_search_assist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "اقتراحات البحث بالذكاء الاصطناعي",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تسهيل البحث واقتراح الحسابات بالذكاء الاصطناعي",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (aiSearchAssistState !is AiSearchAssistState.Idle) {
                item {
                    AiSearchAssistCard(
                        state = aiSearchAssistState,
                        onScanSuggestedHandle = { handle ->
                            identifierInput = handle
                            selectedType = IdentifierType.USERNAME
                            autoDetectedLabel = IdentifierType.USERNAME.labelAr
                            onStartScan(handle, IdentifierType.USERNAME)
                        }
                    )
                }
            }

            // One-Tap Safe Browsing & Tracker Blocking Simulation Card
            item {
                val currentSafety = latestScan?.let { (100 - it.exposureScore.toInt()).coerceIn(0, 100) }
                SafeBrowsingSimulationCard(
                    state = safeBrowsingState,
                    currentSafetyScore = currentSafety,
                    onToggleSafeBrowsing = { onToggleSafeBrowsing(scans) },
                    onTogglePlatformHardening = onTogglePlatformHardening
                )
            }

            // 30-Day Historical Digital Safety Score Trend Chart
            item {
                DigitalSafetyTrendChart(
                    scans = scans,
                    onScanSelected = onOpenScanDetail
                )
            }

            // Home Chart of Recent Scans Highlighting High Exposure
            item {
                InteractiveExposureChart(
                    scans = scans,
                    onScanSelected = onOpenScanDetail
                )
            }

            // AI Pattern Summary Card from Latest Scan
            if (latestScan != null && (latestScan.aiPatterns.isNotBlank() || latestScan.aiSummary.isNotBlank())) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenScanDetail(latestScan) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "تحليل Gemini",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "تحليل الأنماط بالذكاء الاصطناعي",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = latestScan.aiPatterns.ifBlank { latestScan.aiSummary },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Real-time Active Accounts Classified by Exposure Level
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "الحسابات المكتشفة حالياً حسب الحساسية",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${activeAccounts.size} حساب",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (activeAccounts.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا توجد حسابات مكتشفة في السجل بعد. أدخل اسم مستخدم أو بريداً أو رقم هاتف لبدء أول فحص حقيقي.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(activeAccounts, key = { "${it.second.id}_${it.first.platform}_${it.first.username}" }) { (account, parentScan) ->
                    val level = account.sensitivityEnum()
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, sensitivityColor(level).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenScanDetail(parentScan) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${account.platform} • ${account.username}",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "المعرّف: ${parentScan.identifier} • ${formatScanDate(parentScan)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SensitivityBadge(level = level)
                        }
                    }
                }
            }
        }
    }
}
