package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiPrivacyAnalyzer
import com.example.model.AccountStatus
import com.example.model.AiSearchAssistResult
import com.example.model.DiscoveredAccount
import com.example.model.ExposureComparison
import com.example.model.IdentifierType
import com.example.model.PlatformCategory
import com.example.model.PostPrivacyCheckResult
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import com.example.network.DigitalFootprintScanner
import com.example.pdf.PdfReportExporter
import com.example.repository.ScanRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiGuardState {
    data object Idle : AiGuardState
    data object Loading : AiGuardState
    data class Success(val result: PostPrivacyCheckResult) : AiGuardState
    data class Error(val message: String) : AiGuardState
}

sealed interface AiSearchAssistState {
    data object Idle : AiSearchAssistState
    data object Loading : AiSearchAssistState
    data class Success(val identifier: String, val type: IdentifierType, val result: AiSearchAssistResult) : AiSearchAssistState
    data class Error(val message: String) : AiSearchAssistState
}

data class ScanProgressState(
    val isScanning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentPlatform: String = "",
    val errorMessage: String? = null
)

data class SafeBrowsingTrackerRule(
    val name: String,
    val domainPattern: String,
    val blockedCount: Int
)

data class SafeBrowsingPlatformAction(
    val platform: String,
    val recommendation: String,
    val settingsUrl: String,
    val hardened: Boolean
)

data class SafeBrowsingSimState(
    val isEnabled: Boolean = false,
    val isRunning: Boolean = false,
    val statusText: String = "غير مفعّل — وضع المحاكاة جاهز",
    val projectedScoreBoost: Int = 0,
    val blockedTrackers: List<SafeBrowsingTrackerRule> = emptyList(),
    val platformActions: List<SafeBrowsingPlatformAction> = emptyList()
)

class FootprintViewModel(
    private val repository: ScanRepository,
    private val scanner: DigitalFootprintScanner,
    private val analyzer: GeminiPrivacyAnalyzer,
    val currentUserId: String
) : ViewModel() {

    val scansUiState: StateFlow<UiState<List<ScanRecord>>> = repository.observeScans(currentUserId)
        .map<List<ScanRecord>, UiState<List<ScanRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing scans", rootError)
            emit(UiState.Error(rootError.message ?: "تعذر تحميل سجل الفحوصات"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _scanProgress = MutableStateFlow(ScanProgressState())
    val scanProgress: StateFlow<ScanProgressState> = _scanProgress.asStateFlow()

    private val _selectedScanId = MutableStateFlow<String?>(null)
    val selectedScanId: StateFlow<String?> = _selectedScanId.asStateFlow()

    private val _activeLocalScan = MutableStateFlow<ScanRecord?>(null)
    val activeLocalScan: StateFlow<ScanRecord?> = _activeLocalScan.asStateFlow()

    private val _aiLoadingScanId = MutableStateFlow<String?>(null)
    val aiLoadingScanId: StateFlow<String?> = _aiLoadingScanId.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _aiGuardState = MutableStateFlow<AiGuardState>(AiGuardState.Idle)
    val aiGuardState: StateFlow<AiGuardState> = _aiGuardState.asStateFlow()

    // Filters for Scan Detail
    private val _categoryFilter = MutableStateFlow<PlatformCategory?>(null)
    val categoryFilter: StateFlow<PlatformCategory?> = _categoryFilter.asStateFlow()

    private val _sensitivityFilter = MutableStateFlow<SensitivityLevel?>(null)
    val sensitivityFilter: StateFlow<SensitivityLevel?> = _sensitivityFilter.asStateFlow()

    private val _onlyFoundFilter = MutableStateFlow(false)
    val onlyFoundFilter: StateFlow<Boolean> = _onlyFoundFilter.asStateFlow()

    // Filters for History
    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    private val _historyTypeFilter = MutableStateFlow<IdentifierType?>(null)
    val historyTypeFilter: StateFlow<IdentifierType?> = _historyTypeFilter.asStateFlow()

    // Comparison selection
    private val _compareOlderId = MutableStateFlow<String?>(null)
    val compareOlderId: StateFlow<String?> = _compareOlderId.asStateFlow()

    private val _compareNewerId = MutableStateFlow<String?>(null)
    val compareNewerId: StateFlow<String?> = _compareNewerId.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _safeBrowsingState = MutableStateFlow(SafeBrowsingSimState())
    val safeBrowsingState: StateFlow<SafeBrowsingSimState> = _safeBrowsingState.asStateFlow()

    private val _aiSearchAssistState = MutableStateFlow<AiSearchAssistState>(AiSearchAssistState.Idle)
    val aiSearchAssistState: StateFlow<AiSearchAssistState> = _aiSearchAssistState.asStateFlow()

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun selectScan(scan: ScanRecord) {
        _selectedScanId.value = scan.id
        _activeLocalScan.value = scan
        _aiError.value = null
    }

    fun setCategoryFilter(category: PlatformCategory?) {
        _categoryFilter.value = category
    }

    fun setSensitivityFilter(level: SensitivityLevel?) {
        _sensitivityFilter.value = level
    }

    fun setOnlyFoundFilter(onlyFound: Boolean) {
        _onlyFoundFilter.value = onlyFound
    }

    fun setHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun setHistoryTypeFilter(type: IdentifierType?) {
        _historyTypeFilter.value = type
    }

    fun selectComparisonPair(olderId: String, newerId: String) {
        _compareOlderId.value = olderId
        _compareNewerId.value = newerId
    }

    fun startRealScan(
        identifier: String,
        type: IdentifierType,
        onScanSaved: (String) -> Unit
    ) {
        val trimmed = identifier.trim()
        if (trimmed.isBlank()) {
            _scanProgress.value = ScanProgressState(errorMessage = "يرجى إدخال رقم هاتف أو بريد إلكتروني أو اسم مستخدم")
            return
        }
        if (type == IdentifierType.EMAIL && !trimmed.contains("@")) {
            _scanProgress.value = ScanProgressState(errorMessage = "يرجى إدخال بريد إلكتروني صحيح")
            return
        }
        if (type == IdentifierType.PHONE && trimmed.count { it.isDigit() } < 7) {
            _scanProgress.value = ScanProgressState(errorMessage = "يرجى إدخال رقم هاتف دولي صحيح (7 أرقام على الأقل)")
            return
        }

        viewModelScope.launch {
            _scanProgress.value = ScanProgressState(isScanning = true, completed = 0, total = 1, currentPlatform = "جاري الاتصال بالواجهات العامة...")
            _aiError.value = null
            try {
                val scanned = scanner.scanIdentifier(
                    rawIdentifier = trimmed,
                    type = type,
                    userId = currentUserId,
                    onProgress = { done, total, platform ->
                        _scanProgress.value = ScanProgressState(
                            isScanning = true,
                            completed = done,
                            total = total,
                            currentPlatform = platform
                        )
                    }
                )

                val historyList = (scansUiState.value as? UiState.Success)?.data.orEmpty()
                val aiResult = analyzer.analyzeScanAndHistory(scanned, historyList)
                val enrichedScan = aiResult.fold(
                    onSuccess = { ai ->
                        scanned.copy(
                            aiSummary = ai.summary,
                            aiPatterns = ai.patterns,
                            aiRecommendations = ai.recommendations
                        )
                    },
                    onFailure = { err ->
                        _aiError.value = err.message
                        scanned
                    }
                )

                val saveResult = repository.saveScan(enrichedScan)
                saveResult.fold(
                    onSuccess = { newId ->
                        val savedWithId = enrichedScan.copy(id = newId)
                        _selectedScanId.value = newId
                        _activeLocalScan.value = savedWithId
                        _scanProgress.value = ScanProgressState(isScanning = false)
                        onScanSaved(newId)
                    },
                    onFailure = { err ->
                        _scanProgress.value = ScanProgressState(
                            isScanning = false,
                            errorMessage = err.localizedMessage ?: "تعذر حفظ الفحص في السحابة"
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scan failed", e)
                _scanProgress.value = ScanProgressState(
                    isScanning = false,
                    errorMessage = e.localizedMessage ?: "حدث خطأ أثناء الفحص المباشر"
                )
            }
        }
    }

    fun regenerateAiForScan(scan: ScanRecord) {
        if (scan.id.isBlank()) return
        viewModelScope.launch {
            _aiLoadingScanId.value = scan.id
            _aiError.value = null
            val historyList = (scansUiState.value as? UiState.Success)?.data.orEmpty()
            val aiResult = analyzer.analyzeScanAndHistory(scan, historyList)
            aiResult.fold(
                onSuccess = { ai ->
                    val updateRes = repository.updateScanAiInsights(
                        userId = currentUserId,
                        scanId = scan.id,
                        summary = ai.summary,
                        patterns = ai.patterns,
                        recommendations = ai.recommendations
                    )
                    updateRes.onFailure { err ->
                        _aiError.value = err.localizedMessage ?: "تعذر تحديث التوصيات"
                    }
                },
                onFailure = { err ->
                    _aiError.value = err.message ?: "تعذر تشغيل تحليل Gemini"
                }
            )
            _aiLoadingScanId.value = null
        }
    }

    fun deleteScan(scanId: String) {
        viewModelScope.launch {
            repository.deleteScan(currentUserId, scanId).fold(
                onSuccess = {
                    if (_selectedScanId.value == scanId) {
                        _selectedScanId.value = null
                        _activeLocalScan.value = null
                    }
                    _actionMessage.value = "تم حذف الفحص من السجل"
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر حذف الفحص"
                }
            )
        }
    }

    fun checkPostPrivacy(draftText: String) {
        viewModelScope.launch {
            _aiGuardState.value = AiGuardState.Loading
            val res = analyzer.analyzePostPrivacyRisk(draftText)
            res.fold(
                onSuccess = { _aiGuardState.value = AiGuardState.Success(it) },
                onFailure = { _aiGuardState.value = AiGuardState.Error(it.message ?: "فشل الفحص") }
            )
        }
    }

    fun requestAiSearchAssist(identifier: String, type: IdentifierType) {
        val trimmed = identifier.trim()
        if (trimmed.isBlank()) {
            _aiSearchAssistState.value = AiSearchAssistState.Error("أدخل رقم هاتف أو بريد إلكتروني أو اسم مستخدم أولاً")
            return
        }
        viewModelScope.launch {
            _aiSearchAssistState.value = AiSearchAssistState.Loading
            val res = analyzer.generateSearchAssist(trimmed, type)
            res.fold(
                onSuccess = { _aiSearchAssistState.value = AiSearchAssistState.Success(trimmed, type, it) },
                onFailure = { _aiSearchAssistState.value = AiSearchAssistState.Error(it.message ?: "تعذر تشغيل مساعد البحث الذكي") }
            )
        }
    }

    fun clearAiSearchAssist() {
        _aiSearchAssistState.value = AiSearchAssistState.Idle
    }

    fun exportPdf(context: Context, scan: ScanRecord, onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            PdfReportExporter.exportAndSharePdf(context, scan).fold(
                onSuccess = { intent -> onIntentReady(intent) },
                onFailure = { err -> _actionMessage.value = err.localizedMessage ?: "فشل إنشاء ملف PDF" }
            )
        }
    }

    fun buildComparison(older: ScanRecord, newer: ScanRecord): ExposureComparison {
        val olderFound = older.accounts.filter { it.statusEnum() == AccountStatus.FOUND }
        val newerFound = newer.accounts.filter { it.statusEnum() == AccountStatus.FOUND }

        val olderPlatforms = olderFound.associateBy { it.platform }
        val newerPlatforms = newerFound.associateBy { it.platform }

        val newlyExposed = newerFound.filter { it.platform !in olderPlatforms }
        val resolved = olderFound.filter { it.platform !in newerPlatforms }
        val persistent = newerFound.filter { it.platform in olderPlatforms }

        val highOlder = olderFound.count {
            it.sensitivityEnum() == SensitivityLevel.CRITICAL || it.sensitivityEnum() == SensitivityLevel.HIGH
        }
        val highNewer = newerFound.count {
            it.sensitivityEnum() == SensitivityLevel.CRITICAL || it.sensitivityEnum() == SensitivityLevel.HIGH
        }

        return ExposureComparison(
            olderScan = older,
            newerScan = newer,
            scoreDelta = (newer.exposureScore - older.exposureScore).toInt(),
            foundDelta = (newer.foundCount - older.foundCount).toInt(),
            highRiskOlderCount = highOlder,
            highRiskNewerCount = highNewer,
            newlyExposedPlatforms = newlyExposed,
            resolvedPlatforms = resolved,
            persistentPlatforms = persistent
        )
    }

    fun toggleOneTapSafeBrowsing(scans: List<ScanRecord>) {
        val current = _safeBrowsingState.value
        if (current.isRunning) return

        if (current.isEnabled) {
            _safeBrowsingState.value = SafeBrowsingSimState(
                isEnabled = false,
                isRunning = false,
                statusText = "تم إيقاف محاكاة التصفح الآمن"
            )
            _actionMessage.value = "تم إيقاف وضع محاكاة التصفح الآمن"
            return
        }

        viewModelScope.launch {
            _safeBrowsingState.value = current.copy(
                isRunning = true,
                statusText = "جاري محاكاة حجب أدوات التتبع وتحليل الحسابات..."
            )
            delay(350)

            val discoveredAccounts = scans
                .flatMap { it.accounts }
                .filter {
                    it.statusEnum() == AccountStatus.FOUND ||
                        it.statusEnum() == AccountStatus.REQUIRES_VERIFICATION
                }
                .distinctBy { it.platform }

            val trackerRules = buildList {
                add(SafeBrowsingTrackerRule("Meta Pixel & Cross-App SDK", "connect.facebook.net", 14))
                add(SafeBrowsingTrackerRule("X / Twitter Ads Telemetry", "analytics.twitter.com", 9))
                add(SafeBrowsingTrackerRule("TikTok Analytics Beacon", "analytics.tiktok.com", 11))
                add(SafeBrowsingTrackerRule("LinkedIn Insight Tag", "snap.licdn.com", 6))
                add(SafeBrowsingTrackerRule("Third-Party Fingerprinting", "telemetry & ad-id scripts", 18))
            }

            _safeBrowsingState.value = _safeBrowsingState.value.copy(
                statusText = "جاري محاكاة تحسين إعدادات الخصوصية للحسابات المكتشفة..."
            )
            delay(350)

            val actions = if (discoveredAccounts.isEmpty()) {
                listOf(
                    SafeBrowsingPlatformAction(
                        platform = "Facebook",
                        recommendation = "تعطيل البحث برقم الهاتف والبريد الإلكتروني",
                        settingsUrl = "https://www.facebook.com/settings?tab=privacy",
                        hardened = true
                    ),
                    SafeBrowsingPlatformAction(
                        platform = "X (Twitter)",
                        recommendation = "إيقاف تخصيص الإعلانات ومشاركة البيانات",
                        settingsUrl = "https://x.com/settings/privacy_and_safety",
                        hardened = true
                    ),
                    SafeBrowsingPlatformAction(
                        platform = "Instagram",
                        recommendation = "تقييد ظهور النشاط والبحث عبر جهات الاتصال",
                        settingsUrl = "https://www.instagram.com/accounts/privacy_and_security/",
                        hardened = true
                    )
                )
            } else {
                discoveredAccounts.take(8).map { acc ->
                    SafeBrowsingPlatformAction(
                        platform = acc.platform,
                        recommendation = privacyHardeningTipFor(acc.platform),
                        settingsUrl = privacySettingsUrlFor(acc.platform, acc.profileUrl),
                        hardened = true
                    )
                }
            }

            val boost = (12 + actions.size * 3).coerceAtMost(35)
            _safeBrowsingState.value = SafeBrowsingSimState(
                isEnabled = true,
                isRunning = false,
                statusText = "محاكاة الحماية نشطة: تم حجب ${trackerRules.sumOf { it.blockedCount }} متتبعاً وتحسين ${actions.size} منصات",
                projectedScoreBoost = boost,
                blockedTrackers = trackerRules,
                platformActions = actions
            )
            _actionMessage.value = "تم تفعيل محاكاة التصفح الآمن وتحسين الخصوصية"
        }
    }

    fun togglePlatformHardening(platform: String) {
        val current = _safeBrowsingState.value
        val updatedActions = current.platformActions.map { act ->
            if (act.platform == platform) act.copy(hardened = !act.hardened) else act
        }
        val activeCount = updatedActions.count { it.hardened }
        val boost = if (activeCount == 0) 0 else (10 + activeCount * 3).coerceAtMost(35)
        _safeBrowsingState.value = current.copy(
            platformActions = updatedActions,
            projectedScoreBoost = boost
        )
    }

    private fun privacyHardeningTipFor(platform: String): String = when {
        platform.contains("Facebook") -> "إخفاء قائمة الأصدقاء وتعطيل البحث بالبريد والهاتف"
        platform.contains("Twitter") || platform.startsWith("X") -> "تعطيل تتبع الإعلانات وقابلية الاكتشاف بالرقم"
        platform.contains("Instagram") -> "تحويل الحساب لخاص وإيقاف حالة النشاط"
        platform.contains("LinkedIn") -> "إخفاء البريد والهاتف من الظهور العام لمحركات البحث"
        platform.contains("TikTok") -> "إلغاء اقتراح الحساب للآخرين وتقييد التنزيلات"
        platform.contains("GitHub") -> "تفعيل إخفاء البريد الشخصي Keep my email addresses private"
        platform.contains("Reddit") -> "إيقاف أرشفة الملف في محركات البحث وتخصيص الإعلانات"
        platform.contains("Telegram") -> "ضبط ظهور رقم الهاتف على 'لا أحد' وحماية التوجيه"
        else -> "مراجعة الخصوصية وتفعيل المصادقة الثنائية 2FA"
    }

    private fun privacySettingsUrlFor(platform: String, fallbackUrl: String): String = when {
        platform.contains("Facebook") -> "https://www.facebook.com/settings?tab=privacy"
        platform.contains("Twitter") || platform.startsWith("X") -> "https://x.com/settings/privacy_and_safety"
        platform.contains("Instagram") -> "https://www.instagram.com/accounts/privacy_and_security/"
        platform.contains("LinkedIn") -> "https://www.linkedin.com/mypreferences/d/categories/privacy"
        platform.contains("TikTok") -> "https://www.tiktok.com/setting"
        platform.contains("GitHub") -> "https://github.com/settings/emails"
        platform.contains("Reddit") -> "https://www.reddit.com/settings/privacy"
        else -> fallbackUrl.ifBlank { "https://duckduckgo.com/" }
    }

    companion object {
        private const val TAG = "FootprintViewModel"
    }
}
