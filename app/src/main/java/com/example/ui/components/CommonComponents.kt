package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AccountStatus
import com.example.model.DiscoveredAccount
import com.example.model.PlatformCategory
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskCritical
import com.example.ui.theme.RiskHigh
import com.example.ui.theme.RiskLow
import com.example.ui.theme.RiskMedium
import com.example.ui.theme.RiskNeutral
import com.example.viewmodel.AiSearchAssistState
import com.example.viewmodel.SafeBrowsingSimState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun sensitivityColor(level: SensitivityLevel): Color = when (level) {
    SensitivityLevel.CRITICAL -> RiskCritical
    SensitivityLevel.HIGH -> RiskHigh
    SensitivityLevel.MEDIUM -> RiskMedium
    SensitivityLevel.LOW -> RiskLow
}

fun statusColor(status: AccountStatus): Color = when (status) {
    AccountStatus.FOUND -> RiskCritical
    AccountStatus.REQUIRES_VERIFICATION -> RiskHigh
    AccountStatus.PRIVACY_RESTRICTED -> RiskMedium
    AccountStatus.NOT_FOUND -> RiskNeutral
}

fun formatScanDate(scan: ScanRecord): String {
    val date = scan.createdAt?.toDate() ?: Date()
    return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(date)
}

fun openSafeExternalUrl(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
        Toast.makeText(context, "الرابط غير صالح للفتح", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "تعذر فتح المتصفح لهذا الرابط", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun SensitivityBadge(level: SensitivityLevel, modifier: Modifier = Modifier) {
    val color = sensitivityColor(level)
    Surface(
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = level.labelAr,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatusPill(status: AccountStatus, modifier: Modifier = Modifier) {
    val color = statusColor(status)
    val icon = when (status) {
        AccountStatus.FOUND -> Icons.Default.Warning
        AccountStatus.REQUIRES_VERIFICATION -> Icons.Default.VerifiedUser
        AccountStatus.PRIVACY_RESTRICTED -> Icons.Default.Lock
        AccountStatus.NOT_FOUND -> Icons.Default.CheckCircle
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.labelAr,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = status.labelAr,
                color = color,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun AccountDiscoveryCard(
    account: DiscoveredAccount,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val status = account.statusEnum()
    val sensitivity = account.sensitivityEnum()
    val category = account.categoryEnum()
    val borderColor = if (status == AccountStatus.FOUND) {
        sensitivityColor(sensitivity).copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("account_card_${account.platform}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (account.avatarUrl.startsWith("https://")) {
                        AsyncImage(
                            model = account.avatarUrl,
                            contentDescription = "صورة ملف ${account.platform}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = when (category) {
                                    PlatformCategory.DEVELOPER_TECH -> Icons.Default.Code
                                    PlatformCategory.BREACH_IDENTITY -> Icons.Default.Security
                                    PlatformCategory.MESSAGING_WEB -> Icons.Default.Public
                                    PlatformCategory.SOCIAL_MEDIA -> Icons.Default.Person
                                },
                                contentDescription = account.platform,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = account.platform,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (account.username.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AlternateEmail,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = account.username,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                SensitivityBadge(level = sensitivity)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(status = status)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = category.labelAr,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (account.displayName.isNotBlank() && account.displayName != account.username) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "الاسم الظاهر: ${account.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (account.activitySummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = account.activitySummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Dedicated Source & Direct Verification Link Section
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = "مصدر العثور على الحساب",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "مصدر العثور على الحساب: ${account.sourceName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (account.profileUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = account.profileUrl,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { openSafeExternalUrl(context, account.profileUrl) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("verify_button_${account.platform}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "تحقق من الحساب",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تحقق من الحساب",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveExposureChart(
    scans: List<ScanRecord>,
    onScanSelected: (ScanRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val recent = remember(scans) { scans.take(7).reversed() }
    var selectedIdx by remember(recent) {
        mutableIntStateOf(
            recent.indices.maxByOrNull { recent[it].exposureScore } ?: 0
        )
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مؤشر التعرض لأحدث الفحوصات",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "اضغط على أي عمود لمعاينة التفاصيل (الأعلى تعرضاً مميّز)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (recent.isEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "ستظهر هنا الرسوم البيانية التفاعلية بمجرد إتمام أول فحص حقيقي.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))
                val maxScore = 100f
                val highestIndex = recent.indices.maxByOrNull { recent[it].exposureScore } ?: 0
                val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                val primaryColor = MaterialTheme.colorScheme.primary

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .pointerInput(recent) {
                            detectTapGestures { offset ->
                                val count = recent.size.coerceAtLeast(1)
                                val slotWidth = size.width / count.toFloat()
                                val tapped = (offset.x / slotWidth).toInt().coerceIn(0, count - 1)
                                selectedIdx = tapped
                            }
                        }
                        .testTag("home_exposure_chart")
                ) {
                    val count = recent.size
                    val slotWidth = size.width / count.toFloat()
                    val barWidth = (slotWidth * 0.46f).coerceAtMost(48.dp.toPx())
                    val topPad = 14.dp.toPx()
                    val chartHeight = size.height - topPad - 8.dp.toPx()

                    // Grid lines
                    listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = topPad + chartHeight * (1f - frac)
                        drawLine(
                            color = outlineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    recent.forEachIndexed { idx, scan ->
                        val score = scan.exposureScore.toFloat().coerceIn(4f, maxScore)
                        val barH = (score / maxScore) * chartHeight
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val top = topPad + (chartHeight - barH)
                        val isHighest = idx == highestIndex && scan.exposureScore >= 40
                        val isSelected = idx == selectedIdx
                        val baseColor = when {
                            scan.exposureScore >= 75 -> RiskCritical
                            scan.exposureScore >= 50 -> RiskHigh
                            isHighest -> RiskHigh
                            else -> primaryColor
                        }

                        if (isSelected) {
                            drawRoundRect(
                                color = baseColor.copy(alpha = 0.18f),
                                topLeft = Offset(left - 6.dp.toPx(), topPad - 6.dp.toPx()),
                                size = Size(barWidth + 12.dp.toPx(), chartHeight + 12.dp.toPx()),
                                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                            )
                        }

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(baseColor, baseColor.copy(alpha = 0.45f))
                            ),
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                val focused = recent.getOrNull(selectedIdx) ?: recent.last()
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onScanSelected(focused) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = focused.identifier,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${focused.identifierTypeEnum().labelAr} • مكتشف: ${focused.foundCount}/${focused.totalChecked} • ${formatScanDate(focused)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SensitivityBadge(level = focused.sensitivityEnum())
                    }
                }
            }
        }
    }
}

@Composable
fun DigitalSafetyTrendChart(
    scans: List<ScanRecord>,
    onScanSelected: (ScanRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
    val cutoffMs = remember(scans) { System.currentTimeMillis() - thirtyDaysMs }

    val trendScans = remember(scans, cutoffMs) {
        scans
            .filter { scan ->
                val ts = scan.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                ts >= cutoffMs
            }
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
    }

    val safetyPoints = remember(trendScans) {
        trendScans.map { scan ->
            val safety = (100 - scan.exposureScore.toInt()).coerceIn(0, 100)
            scan to safety
        }
    }

    var selectedIndex by remember(safetyPoints) {
        mutableIntStateOf((safetyPoints.size - 1).coerceAtLeast(0))
    }

    val latestSafety = safetyPoints.lastOrNull()?.second
    val earliestSafety = safetyPoints.firstOrNull()?.second
    val trendDelta = if (latestSafety != null && earliestSafety != null && safetyPoints.size >= 2) {
        latestSafety - earliestSafety
    } else {
        0
    }

    val trendColor = when {
        safetyPoints.isEmpty() -> MaterialTheme.colorScheme.primary
        trendDelta > 0 -> RiskLow
        trendDelta < 0 -> RiskCritical
        (latestSafety ?: 50) >= 60 -> MaterialTheme.colorScheme.primary
        else -> RiskHigh
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, trendColor.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("safety_trend_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(trendColor.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "درجة الأمان الرقمي",
                            tint = trendColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "درجة الأمان الرقمي (آخر 30 يوماً)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "مؤشر الخصوصية الإجمالي (100 = أقصى حماية)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (latestSafety != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$latestSafety/100",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = trendColor
                        )
                        if (safetyPoints.size >= 2) {
                            val deltaLabel = when {
                                trendDelta > 0 -> "تحسن +$trendDelta"
                                trendDelta < 0 -> "تراجع $trendDelta"
                                else -> "مستقر"
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when {
                                        trendDelta > 0 -> Icons.Default.TrendingUp
                                        trendDelta < 0 -> Icons.Default.TrendingDown
                                        else -> Icons.Default.TrendingFlat
                                    },
                                    contentDescription = deltaLabel,
                                    tint = trendColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = deltaLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = trendColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (safetyPoints.isEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "لا توجد فحوصات خلال آخر 30 يوماً بعد. أجرِ فحصك الأول لبدء تتبع درجة الأمان الرقمي ومستوى الخصوصية عبر الزمن.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
                val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                val surfaceBg = MaterialTheme.colorScheme.surface

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .pointerInput(safetyPoints) {
                            detectTapGestures { offset ->
                                if (safetyPoints.size == 1) {
                                    selectedIndex = 0
                                } else {
                                    val padX = 16.dp.toPx()
                                    val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                                    val stepX = usableW / (safetyPoints.size - 1).toFloat()
                                    val tapped = ((offset.x - padX) / stepX + 0.5f)
                                        .toInt()
                                        .coerceIn(0, safetyPoints.size - 1)
                                    selectedIndex = tapped
                                }
                            }
                        }
                        .testTag("safety_trend_canvas")
                ) {
                    val padX = 16.dp.toPx()
                    val padTop = 14.dp.toPx()
                    val padBottom = 14.dp.toPx()
                    val chartW = (size.width - padX * 2).coerceAtLeast(1f)
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                    // Reference grid lines (25%, 50%, 75%, 100%)
                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = padTop + chartH * (1f - frac)
                        drawLine(
                            color = outlineColor,
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac == 0.5f) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null
                        )
                    }

                    val coords = safetyPoints.mapIndexed { idx, (_, score) ->
                        val x = if (safetyPoints.size == 1) {
                            size.width / 2f
                        } else {
                            padX + (idx.toFloat() / (safetyPoints.size - 1).toFloat()) * chartW
                        }
                        val y = padTop + chartH * (1f - (score / 100f))
                        Offset(x, y)
                    }

                    if (coords.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                val prev = coords[i - 1]
                                val curr = coords[i]
                                val midX = (prev.x + curr.x) / 2f
                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, padTop + chartH)
                            lineTo(coords.first().x, padTop + chartH)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    trendColor.copy(alpha = 0.34f),
                                    trendColor.copy(alpha = 0.02f)
                                ),
                                startY = padTop,
                                endY = padTop + chartH
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = trendColor,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Selected vertical marker line
                    val safeSel = selectedIndex.coerceIn(0, coords.lastIndex)
                    val selPoint = coords[safeSel]
                    drawLine(
                        color = trendColor.copy(alpha = 0.45f),
                        start = Offset(selPoint.x, padTop),
                        end = Offset(selPoint.x, padTop + chartH),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )

                    coords.forEachIndexed { idx, pt ->
                        val isSel = idx == safeSel
                        if (isSel) {
                            drawCircle(
                                color = trendColor.copy(alpha = 0.25f),
                                radius = 10.dp.toPx(),
                                center = pt
                            )
                        }
                        drawCircle(
                            color = surfaceBg,
                            radius = if (isSel) 6.dp.toPx() else 4.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = trendColor,
                            radius = if (isSel) 4.dp.toPx() else 3.dp.toPx(),
                            center = pt
                        )
                    }
                }

                // Date axis footer
                val dateFmt = remember { SimpleDateFormat("MM/dd", Locale.getDefault()) }
                val startDateStr = trendScans.firstOrNull()?.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "البداية"
                val endDateStr = trendScans.lastOrNull()?.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "اليوم"
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = startDateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${safetyPoints.size} قراءات خلال 30 يوماً",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = endDateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                val safeIdx = selectedIndex.coerceIn(0, safetyPoints.lastIndex)
                val (focusedScan, focusedSafety) = safetyPoints[safeIdx]
                val prevSafety = if (safeIdx > 0) safetyPoints[safeIdx - 1].second else null
                val stepDeltaText = if (prevSafety != null) {
                    val d = focusedSafety - prevSafety
                    when {
                        d > 0 -> " • تحسن +$d عن الفحص السابق"
                        d < 0 -> " • تراجع $d عن الفحص السابق"
                        else -> " • دون تغيير عن السابق"
                    }
                } else ""

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onScanSelected(focusedScan) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "درجة الأمان: $focusedSafety/100$stepDeltaText",
                                style = MaterialTheme.typography.titleMedium,
                                color = trendColor
                            )
                            Text(
                                text = "${focusedScan.identifier} • ${formatScanDate(focusedScan)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SensitivityBadge(level = focusedScan.sensitivityEnum())
                    }
                }
            }
        }
    }
}

@Composable
fun SafeBrowsingSimulationCard(
    state: SafeBrowsingSimState,
    currentSafetyScore: Int?,
    onToggleSafeBrowsing: () -> Unit,
    onTogglePlatformHardening: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accentColor = if (state.isEnabled) RiskLow else MaterialTheme.colorScheme.primary
    val projectedScore = currentSafetyScore?.let { (it + state.projectedScoreBoost).coerceAtMost(100) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("safe_browsing_sim_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "محاكاة التصفح الآمن",
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "محاكاة التصفح الآمن وحجب التتبع",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isEnabled) RiskLow else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Prominent Simulation Mode Indicator
                Surface(
                    color = RiskHigh.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, RiskHigh.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "وضع المحاكاة",
                        style = MaterialTheme.typography.labelMedium,
                        color = RiskHigh,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.material3.Button(
                onClick = onToggleSafeBrowsing,
                enabled = !state.isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isEnabled) RiskLow else MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("safe_browsing_toggle_button")
            ) {
                if (state.isRunning) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("جاري تطبيق الحماية المحاكاة...")
                } else {
                    Icon(
                        imageVector = if (state.isEnabled) Icons.Default.CheckCircle else Icons.Default.Security,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isEnabled) {
                            "الحماية المحاكاة مفعّلة (اضغط للإيقاف)"
                        } else {
                            "تفعيل التصفح الآمن وتحسين الخصوصية"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (state.isEnabled) {
                Spacer(modifier = Modifier.height(14.dp))

                if (projectedScore != null && currentSafetyScore != null) {
                    Surface(
                        color = RiskLow.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "درجة الأمان المتوقعة بعد تطبيق التحسينات:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$currentSafetyScore ← $projectedScore/100 (+${state.projectedScoreBoost})",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = RiskLow
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Text(
                    text = "أدوات التتبع المحجوبة (محاكاة):",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.blockedTrackers.forEach { tracker ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tracker.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = tracker.domainPattern,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "محجوب (${tracker.blockedCount})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RiskLow,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "تحسين إعدادات الحسابات المكتشفة:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.platformActions.forEach { action ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = action.platform,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = action.recommendation,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    androidx.compose.material3.Switch(
                                        checked = action.hardened,
                                        onCheckedChange = { onTogglePlatformHardening(action.platform) }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { openSafeExternalUrl(context, action.settingsUrl) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "فتح إعدادات الخصوصية",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تطبيق فعلياً عبر إعدادات ${action.platform}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiSearchAssistCard(
    state: AiSearchAssistState,
    onScanSuggestedHandle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state is AiSearchAssistState.Idle) return
    val context = LocalContext.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_search_assist_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "مساعد البحث الذكي",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "مساعد البحث الذكي بالذكاء الاصطناعي",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (state) {
                is AiSearchAssistState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "جاري تحليل المعرّف واقتراح صيغ الحسابات والمنصات عبر Gemini...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is AiSearchAssistState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is AiSearchAssistState.Success -> {
                    val res = state.result
                    if (res.detectedSummary.isNotBlank()) {
                        Text(
                            text = res.detectedSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (res.suggestedHandles.isNotEmpty()) {
                        Text(
                            text = "معرّفات مقترحة للفحص الفوري (اضغط لفحص 19 منصة):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            res.suggestedHandles.forEach { handle ->
                                AssistChip(
                                    onClick = { onScanSuggestedHandle(handle) },
                                    label = {
                                        Text(
                                            text = "@$handle",
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = "فحص $handle",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("ai_handle_chip_$handle")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (res.recommendedApps.isNotEmpty()) {
                        Text(
                            text = "أهم المنصات والتطبيقات المستهدفة:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            res.recommendedApps.forEach { app ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = app,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (res.smartQueries.isNotEmpty()) {
                        Text(
                            text = "استعلامات بحث ذكية عبر الويب:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            res.smartQueries.forEach { q ->
                                OutlinedButton(
                                    onClick = { openSafeExternalUrl(context, q.searchUrl) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = q.title,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = q.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                AiSearchAssistState.Idle -> Unit
            }
        }
    }
}



