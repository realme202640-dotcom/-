package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class IdentifierType(val labelAr: String) {
    USERNAME("اسم المستخدم"),
    EMAIL("البريد الإلكتروني"),
    PHONE("رقم الهاتف");

    companion object {
        fun fromRaw(raw: String): IdentifierType =
            entries.firstOrNull { it.name == raw } ?: USERNAME
    }
}

enum class SensitivityLevel(val labelAr: String, val rank: Int) {
    CRITICAL("حرج", 4),
    HIGH("مرتفع", 3),
    MEDIUM("متوسط", 2),
    LOW("منخفض", 1);

    companion object {
        fun fromRaw(raw: String): SensitivityLevel =
            entries.firstOrNull { it.name == raw } ?: LOW
    }
}

enum class PlatformCategory(val labelAr: String) {
    SOCIAL_MEDIA("تواصل اجتماعي"),
    DEVELOPER_TECH("تقنية ومطورون"),
    MESSAGING_WEB("تراسل والويب"),
    BREACH_IDENTITY("تسريبات وهوية");

    companion object {
        fun fromRaw(raw: String): PlatformCategory =
            entries.firstOrNull { it.name == raw } ?: SOCIAL_MEDIA
    }
}

enum class AccountStatus(val labelAr: String) {
    FOUND("تم العثور عليه"),
    REQUIRES_VERIFICATION("يتطلب تحققاً يدوياً"),
    NOT_FOUND("غير ظاهر"),
    PRIVACY_RESTRICTED("محمي بقيود المنصة");

    companion object {
        fun fromRaw(raw: String): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: REQUIRES_VERIFICATION
    }
}

@Keep
@IgnoreExtraProperties
data class DiscoveredAccount(
    val platform: String = "",
    val category: String = PlatformCategory.SOCIAL_MEDIA.name,
    val status: String = AccountStatus.REQUIRES_VERIFICATION.name,
    val sensitivity: String = SensitivityLevel.LOW.name,
    val username: String = "",
    val displayName: String = "",
    val activitySummary: String = "",
    val sourceName: String = "",
    val profileUrl: String = "",
    val avatarUrl: String = "",
    val checkedAtEpochMs: Long = 0L
) {
    fun categoryEnum(): PlatformCategory = PlatformCategory.fromRaw(category)
    fun statusEnum(): AccountStatus = AccountStatus.fromRaw(status)
    fun sensitivityEnum(): SensitivityLevel = SensitivityLevel.fromRaw(sensitivity)

    fun toMap(): Map<String, Any> = mapOf(
        "platform" to platform.take(80),
        "category" to categoryEnum().name,
        "status" to statusEnum().name,
        "sensitivity" to sensitivityEnum().name,
        "username" to username.take(120),
        "displayName" to displayName.take(120),
        "activitySummary" to activitySummary.take(400),
        "sourceName" to sourceName.take(120),
        "profileUrl" to profileUrl.take(300),
        "avatarUrl" to avatarUrl.take(300),
        "checkedAtEpochMs" to checkedAtEpochMs
    )
}

@Keep
@IgnoreExtraProperties
data class ScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val identifier: String = "",
    val identifierType: String = IdentifierType.USERNAME.name,
    val primaryUsername: String = "",
    val exposureScore: Long = 0L,
    val overallSensitivity: String = SensitivityLevel.LOW.name,
    val totalChecked: Long = 0L,
    val foundCount: Long = 0L,
    val verifyCount: Long = 0L,
    val aiSummary: String = "",
    val aiPatterns: String = "",
    val aiRecommendations: List<String> = emptyList(),
    val accounts: List<DiscoveredAccount> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun identifierTypeEnum(): IdentifierType = IdentifierType.fromRaw(identifierType)
    fun sensitivityEnum(): SensitivityLevel = SensitivityLevel.fromRaw(overallSensitivity)

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "identifier" to identifier.trim().take(160),
        "identifierType" to identifierTypeEnum().name,
        "primaryUsername" to primaryUsername.trim().take(120),
        "exposureScore" to exposureScore.coerceIn(0L, 100L),
        "overallSensitivity" to sensitivityEnum().name,
        "totalChecked" to totalChecked.coerceIn(0L, 100L),
        "foundCount" to foundCount.coerceIn(0L, 100L),
        "verifyCount" to verifyCount.coerceIn(0L, 100L),
        "aiSummary" to aiSummary.take(4000),
        "aiPatterns" to aiPatterns.take(2000),
        "aiRecommendations" to aiRecommendations.take(15).map { it.take(300) },
        "accounts" to accounts.take(30).map { it.toMap() },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class ExposureComparison(
    val olderScan: ScanRecord,
    val newerScan: ScanRecord,
    val scoreDelta: Int,
    val foundDelta: Int,
    val highRiskOlderCount: Int,
    val highRiskNewerCount: Int,
    val newlyExposedPlatforms: List<DiscoveredAccount>,
    val resolvedPlatforms: List<DiscoveredAccount>,
    val persistentPlatforms: List<DiscoveredAccount>
)

data class AiAnalysisResult(
    val summary: String,
    val patterns: String,
    val recommendations: List<String>
)

data class PostPrivacyCheckResult(
    val riskLevel: SensitivityLevel,
    val findings: List<String>,
    val saferRewrite: String,
    val recommendations: List<String>
)

data class AiSearchQuery(
    val title: String,
    val query: String,
    val searchUrl: String
)

data class AiSearchAssistResult(
    val detectedSummary: String,
    val suggestedHandles: List<String>,
    val recommendedApps: List<String>,
    val smartQueries: List<AiSearchQuery>
)

fun detectIdentifierType(raw: String): IdentifierType? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    if (trimmed.contains("@") && !trimmed.startsWith("@")) {
        return IdentifierType.EMAIL
    }
    val digitsCount = trimmed.count { it.isDigit() }
    val onlyPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
    if ((trimmed.startsWith("+") && digitsCount >= 4) || (onlyPhoneChars && digitsCount >= 7)) {
        return IdentifierType.PHONE
    }
    return IdentifierType.USERNAME
}

