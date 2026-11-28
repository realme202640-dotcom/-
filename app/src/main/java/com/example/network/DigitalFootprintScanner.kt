package com.example.network

import android.net.Uri
import android.util.Log
import com.example.model.AccountStatus
import com.example.model.DiscoveredAccount
import com.example.model.IdentifierType
import com.example.model.PlatformCategory
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val TAG = "FootprintScanner"
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

class DigitalFootprintScanner {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(9, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun scanIdentifier(
        rawIdentifier: String,
        type: IdentifierType,
        userId: String,
        onProgress: (completed: Int, total: Int, latestPlatform: String) -> Unit
    ): ScanRecord = withContext(Dispatchers.IO) {
        val cleaned = rawIdentifier.trim()
        require(cleaned.isNotBlank()) { "يرجى إدخال المعرّف أولاً" }

        val results = when (type) {
            IdentifierType.USERNAME -> scanUsername(cleaned.removePrefix("@"), onProgress)
            IdentifierType.EMAIL -> scanEmail(cleaned.lowercase(), onProgress)
            IdentifierType.PHONE -> scanPhone(cleaned, onProgress)
        }

        val foundCount = results.count { it.statusEnum() == AccountStatus.FOUND }
        val verifyCount = results.count { it.statusEnum() == AccountStatus.REQUIRES_VERIFICATION }

        val primaryUsername = results
            .firstOrNull { it.statusEnum() == AccountStatus.FOUND && it.username.isNotBlank() }
            ?.username
            ?: when (type) {
                IdentifierType.USERNAME -> cleaned.removePrefix("@")
                IdentifierType.EMAIL -> cleaned.substringBefore("@")
                IdentifierType.PHONE -> cleaned
            }

        val score = calculateExposureScore(results, type)
        val overallSensitivity = when {
            score >= 75 -> SensitivityLevel.CRITICAL
            score >= 50 -> SensitivityLevel.HIGH
            score >= 25 -> SensitivityLevel.MEDIUM
            else -> SensitivityLevel.LOW
        }

        ScanRecord(
            userId = userId,
            identifier = cleaned,
            identifierType = type.name,
            primaryUsername = primaryUsername,
            exposureScore = score.toLong(),
            overallSensitivity = overallSensitivity.name,
            totalChecked = results.size.toLong(),
            foundCount = foundCount.toLong(),
            verifyCount = verifyCount.toLong(),
            aiSummary = "",
            aiPatterns = "",
            aiRecommendations = emptyList(),
            accounts = results.sortedByDescending { statusPriority(it.statusEnum()) * 10 + it.sensitivityEnum().rank }
        )
    }

    private fun statusPriority(status: AccountStatus): Int = when (status) {
        AccountStatus.FOUND -> 4
        AccountStatus.REQUIRES_VERIFICATION -> 3
        AccountStatus.PRIVACY_RESTRICTED -> 2
        AccountStatus.NOT_FOUND -> 1
    }

    private fun calculateExposureScore(results: List<DiscoveredAccount>, type: IdentifierType): Int {
        var score = 0
        for (acc in results) {
            when (acc.statusEnum()) {
                AccountStatus.FOUND -> {
                    score += when (acc.sensitivityEnum()) {
                        SensitivityLevel.CRITICAL -> 30
                        SensitivityLevel.HIGH -> 18
                        SensitivityLevel.MEDIUM -> 10
                        SensitivityLevel.LOW -> 5
                    }
                }
                AccountStatus.REQUIRES_VERIFICATION -> score += 3
                AccountStatus.PRIVACY_RESTRICTED -> score += 1
                AccountStatus.NOT_FOUND -> Unit
            }
        }
        if (type == IdentifierType.EMAIL && results.any { it.platform.contains("XposedOrNot") && it.statusEnum() == AccountStatus.FOUND }) {
            score = maxOf(score, 68)
        }
        return score.coerceIn(0, 100)
    }

    private suspend fun scanUsername(
        handle: String,
        onProgress: (Int, Int, String) -> Unit
    ): List<DiscoveredAccount> = coroutineScope {
        val safeHandle = Uri.encode(handle)
        val checks: List<Pair<String, suspend () -> DiscoveredAccount>> = listOf(
            "GitHub" to { checkGitHub(handle, safeHandle) },
            "Reddit" to { checkReddit(handle, safeHandle) },
            "GitLab" to { checkGitLab(handle, safeHandle) },
            "DEV Community" to { checkDevTo(handle, safeHandle) },
            "Mastodon" to { checkMastodon(handle, safeHandle) },
            "Hacker News" to { checkHackerNews(handle, safeHandle) },
            "Keybase" to { checkKeybase(handle, safeHandle) },
            "X (Twitter)" to { checkXTwitter(handle, safeHandle) },
            "TikTok" to { checkTikTok(handle, safeHandle) },
            "Instagram" to { checkInstagram(handle, safeHandle) },
            "Facebook" to { checkFacebook(handle, safeHandle) },
            "LinkedIn" to { checkLinkedIn(handle, safeHandle) },
            "Telegram" to { checkTelegram(handle, safeHandle) },
            "YouTube" to { checkYouTube(handle, safeHandle) },
            "Snapchat" to { checkSnapchat(handle, safeHandle) },
            "Pinterest" to { checkPinterest(handle, safeHandle) },
            "Linktree" to { checkLinktree(handle, safeHandle) },
            "Medium" to { checkMedium(handle, safeHandle) },
            "Threads" to { checkThreads(handle, safeHandle) }
        )

        var completed = 0
        val total = checks.size
        val lock = Any()
        checks.map { (name, fn) ->
            async {
                val res = try {
                    fn()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Check failed for $name: ${e.message}")
                    DiscoveredAccount(
                        platform = name,
                        category = PlatformCategory.SOCIAL_MEDIA.name,
                        status = AccountStatus.REQUIRES_VERIFICATION.name,
                        sensitivity = SensitivityLevel.LOW.name,
                        username = handle,
                        displayName = handle,
                        activitySummary = "تعذر الاتصال المؤقت بالواجهة؛ استخدم رابط التحقق المباشر.",
                        sourceName = "$name Public Endpoint",
                        profileUrl = defaultUrlForPlatform(name, safeHandle),
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                }
                val currentCount = synchronized(lock) {
                    completed += 1
                    completed
                }
                onProgress(currentCount, total, name)
                res
            }
        }.awaitAll()
    }

    private suspend fun scanEmail(
        email: String,
        onProgress: (Int, Int, String) -> Unit
    ): List<DiscoveredAccount> = coroutineScope {
        val localPart = email.substringBefore("@").replace(Regex("[^a-zA-Z0-9._-]"), "")
        val safeEmail = Uri.encode(email)
        val safeHandle = Uri.encode(localPart)

        val checks = mutableListOf<Pair<String, suspend () -> DiscoveredAccount>>(
            "Gravatar" to { checkGravatar(email) },
            "XposedOrNot (فحص التسريبات)" to { checkXposedOrNot(email, safeEmail) },
            "GitHub (بحث البريد)" to { checkGitHubByEmail(email, safeEmail) }
        )
        if (localPart.isNotBlank()) {
            checks += "GitHub (المعرّف المستخرج)" to { checkGitHub(localPart, safeHandle) }
            checks += "X (Twitter)" to { checkXTwitter(localPart, safeHandle) }
            checks += "Instagram" to { checkInstagram(localPart, safeHandle) }
            checks += "Facebook" to { checkFacebook(localPart, safeHandle) }
            checks += "LinkedIn" to { checkLinkedIn(localPart, safeHandle) }
            checks += "TikTok" to { checkTikTok(localPart, safeHandle) }
            checks += "Telegram" to { checkTelegram(localPart, safeHandle) }
            checks += "YouTube" to { checkYouTube(localPart, safeHandle) }
            checks += "Reddit" to { checkReddit(localPart, safeHandle) }
            checks += "Snapchat" to { checkSnapchat(localPart, safeHandle) }
            checks += "Pinterest" to { checkPinterest(localPart, safeHandle) }
            checks += "Linktree" to { checkLinktree(localPart, safeHandle) }
        }

        var completed = 0
        val total = checks.size
        val lock = Any()
        checks.map { (name, fn) ->
            async {
                val res = try {
                    fn()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Email check failed for $name: ${e.message}")
                    DiscoveredAccount(
                        platform = name,
                        category = PlatformCategory.BREACH_IDENTITY.name,
                        status = AccountStatus.REQUIRES_VERIFICATION.name,
                        sensitivity = SensitivityLevel.MEDIUM.name,
                        username = localPart.ifBlank { email },
                        displayName = email,
                        activitySummary = "تعذر الوصول للواجهة العامة حالياً؛ يُرجى التحقق المباشر.",
                        sourceName = "$name Public API",
                        profileUrl = defaultUrlForPlatform(name, safeHandle),
                        checkedAtEpochMs = System.currentTimeMillis()
                    )
                }
                val currentCount = synchronized(lock) {
                    completed += 1
                    completed
                }
                onProgress(currentCount, total, name)
                res
            }
        }.awaitAll()
    }

    private suspend fun scanPhone(
        rawPhone: String,
        onProgress: (Int, Int, String) -> Unit
    ): List<DiscoveredAccount> = coroutineScope {
        val digits = rawPhone.filter { it.isDigit() }
        val normalized = "+$digits"
        val now = System.currentTimeMillis()

        val checks = listOf<Pair<String, suspend () -> DiscoveredAccount>>(
            "Telegram (رابط الرقم)" to {
                val url = "https://t.me/+$digits"
                val resp = fetchSimple(url)
                val body = resp.body.orEmpty()
                val hasProfile = resp.code == 200 && body.contains("tgme_page_title") && !body.contains("If you have <strong>Telegram</strong>, you can contact")
                DiscoveredAccount(
                    platform = "Telegram",
                    category = PlatformCategory.MESSAGING_WEB.name,
                    status = if (hasProfile) AccountStatus.FOUND.name else AccountStatus.REQUIRES_VERIFICATION.name,
                    sensitivity = if (hasProfile) SensitivityLevel.HIGH.name else SensitivityLevel.MEDIUM.name,
                    username = normalized,
                    displayName = if (hasProfile) extractOgTitle(body) ?: normalized else normalized,
                    activitySummary = if (hasProfile) "ملف عام ظاهر عبر رابط الرقم على تيليجرام" else "تحقق من إعدادات خصوصية رقم الهاتف داخل تيليجرام",
                    sourceName = "Telegram t.me Public Endpoint",
                    profileUrl = url,
                    checkedAtEpochMs = now
                )
            },
            "WhatsApp" to {
                DiscoveredAccount(
                    platform = "WhatsApp",
                    category = PlatformCategory.MESSAGING_WEB.name,
                    status = AccountStatus.REQUIRES_VERIFICATION.name,
                    sensitivity = SensitivityLevel.MEDIUM.name,
                    username = normalized,
                    displayName = normalized,
                    activitySummary = "تسمح المنصة بالتحقق المباشر عبر رابط wa.me دون كشف بيانات عامة تلقائياً.",
                    sourceName = "WhatsApp Official Deep Link (wa.me)",
                    profileUrl = "https://wa.me/$digits",
                    checkedAtEpochMs = now
                )
            },
            "Truecaller" to {
                DiscoveredAccount(
                    platform = "Truecaller",
                    category = PlatformCategory.MESSAGING_WEB.name,
                    status = AccountStatus.REQUIRES_VERIFICATION.name,
                    sensitivity = SensitivityLevel.HIGH.name,
                    username = normalized,
                    displayName = normalized,
                    activitySummary = "فحص دليل الأرقام العام يتطلب تسجيل الدخول في Truecaller — اضغط 'تحقق من الحساب' للمراجعة المباشرة.",
                    sourceName = "Truecaller Web Directory Lookup",
                    profileUrl = "https://www.truecaller.com/search/global/$digits",
                    checkedAtEpochMs = now
                )
            },
            "Snapchat" to {
                phoneRestrictedPlatform(
                    platform = "Snapchat",
                    phone = normalized,
                    verifyUrl = "https://accounts.snapchat.com/accounts/login",
                    now = now
                )
            },
            "Signal" to {
                DiscoveredAccount(
                    platform = "Signal",
                    category = PlatformCategory.MESSAGING_WEB.name,
                    status = AccountStatus.PRIVACY_RESTRICTED.name,
                    sensitivity = SensitivityLevel.LOW.name,
                    username = normalized,
                    displayName = normalized,
                    activitySummary = "يعتمد Signal على تشفير معرفات الأرقام ولا يوفر واجهة بحث عامة؛ راجع خيار 'من يمكنه العثور عليّ عبر رقمي' داخل التطبيق.",
                    sourceName = "Signal Privacy Architecture",
                    profileUrl = "https://support.signal.org/hc/articles/6712070553754",
                    checkedAtEpochMs = now
                )
            },
            "Facebook" to {
                phoneRestrictedPlatform(
                    platform = "Facebook",
                    phone = normalized,
                    verifyUrl = "https://www.facebook.com/settings?tab=privacy",
                    now = now
                )
            },
            "X (Twitter)" to {
                phoneRestrictedPlatform(
                    platform = "X (Twitter)",
                    phone = normalized,
                    verifyUrl = "https://x.com/settings/contacts",
                    now = now
                )
            },
            "Instagram" to {
                phoneRestrictedPlatform(
                    platform = "Instagram",
                    phone = normalized,
                    verifyUrl = "https://www.instagram.com/accounts/privacy_and_security/",
                    now = now
                )
            },
            "LinkedIn" to {
                phoneRestrictedPlatform(
                    platform = "LinkedIn",
                    phone = normalized,
                    verifyUrl = "https://www.linkedin.com/mypreferences/d/visibility/phone-number",
                    now = now
                )
            },
            "TikTok" to {
                phoneRestrictedPlatform(
                    platform = "TikTok",
                    phone = normalized,
                    verifyUrl = "https://www.tiktok.com/setting",
                    now = now
                )
            }
        )

        var completed = 0
        val total = checks.size
        val lock = Any()
        checks.map { (name, fn) ->
            async {
                val res = try {
                    fn()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Phone check failed for $name: ${e.message}")
                    phoneRestrictedPlatform(
                        platform = name,
                        phone = normalized,
                        verifyUrl = defaultUrlForPlatform(name, digits),
                        now = now
                    )
                }
                val currentCount = synchronized(lock) {
                    completed += 1
                    completed
                }
                onProgress(currentCount, total, name)
                res
            }
        }.awaitAll()
    }

    private fun phoneRestrictedPlatform(
        platform: String,
        phone: String,
        verifyUrl: String,
        now: Long
    ): DiscoveredAccount = DiscoveredAccount(
        platform = platform,
        category = PlatformCategory.SOCIAL_MEDIA.name,
        status = AccountStatus.PRIVACY_RESTRICTED.name,
        sensitivity = SensitivityLevel.LOW.name,
        username = phone,
        displayName = phone,
        activitySummary = "تحظر واجهة $platform الرسمية البحث العلني برقم الهاتف؛ راجع إعدادات القابلية للاكتشاف لحماية رقمك.",
        sourceName = "$platform Official Privacy Policy & Settings",
        profileUrl = verifyUrl,
        checkedAtEpochMs = now
    )

    private fun checkGitHub(handle: String, safeHandle: String): DiscoveredAccount {
        val apiUrl = "https://api.github.com/users/$safeHandle"
        val resp = fetchSimple(apiUrl, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val login = json.optString("login", handle)
            val name = json.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: login
            val repos = json.optInt("public_repos", 0)
            val followers = json.optInt("followers", 0)
            val bio = json.optString("bio").takeIf { it.isNotBlank() && it != "null" }
            val htmlUrl = json.optString("html_url", "https://github.com/$safeHandle")
            val avatar = json.optString("avatar_url", "")
            val updated = json.optString("updated_at", "").take(10)
            val summary = buildString {
                append("المستودعات العامة: $repos • المتابعون: $followers")
                if (updated.isNotBlank()) append(" • آخر نشاط: $updated")
                if (!bio.isNullOrBlank()) append("\nالنبذة: ${bio.take(120)}")
            }
            return DiscoveredAccount(
                platform = "GitHub",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.FOUND.name,
                sensitivity = if (bio != null || repos > 0) SensitivityLevel.MEDIUM.name else SensitivityLevel.LOW.name,
                username = login,
                displayName = name,
                activitySummary = summary,
                sourceName = "GitHub REST API v3",
                profileUrl = htmlUrl,
                avatarUrl = avatar,
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "GitHub",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = if (resp.code == 404) AccountStatus.NOT_FOUND.name else AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = if (resp.code == 404) "لم يتم العثور على حساب عام مطابق على GitHub." else "رمز الاستجابة ${resp.code} — اضغط للتحقق المباشر.",
            sourceName = "GitHub REST API v3",
            profileUrl = "https://github.com/$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkReddit(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://www.reddit.com/user/$safeHandle/about.json"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val data = JSONObject(resp.body).optJSONObject("data")
            if (data != null && data.has("name")) {
                val name = data.optString("name", handle)
                val karma = data.optInt("total_karma", 0)
                val avatar = data.optString("icon_img", "").substringBefore("?")
                val desc = data.optJSONObject("subreddit")?.optString("public_description").orEmpty()
                val summary = buildString {
                    append("إجمالي نقاط التفاعل (Karma): $karma")
                    if (desc.isNotBlank()) append("\nالنبذة: ${desc.take(120)}")
                }
                return DiscoveredAccount(
                    platform = "Reddit",
                    category = PlatformCategory.SOCIAL_MEDIA.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = if (karma > 100) SensitivityLevel.HIGH.name else SensitivityLevel.MEDIUM.name,
                    username = "u/$name",
                    displayName = name,
                    activitySummary = summary,
                    sourceName = "Reddit Public JSON API",
                    profileUrl = "https://www.reddit.com/user/$safeHandle",
                    avatarUrl = avatar,
                    checkedAtEpochMs = now
                )
            }
        }
        return DiscoveredAccount(
            platform = "Reddit",
            category = PlatformCategory.SOCIAL_MEDIA.name,
            status = if (resp.code == 404) AccountStatus.NOT_FOUND.name else AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = if (resp.code == 404) "لا يوجد ملف عام بهذا المعرّف على Reddit." else "واجهة Reddit تطلبت تحققاً (${resp.code}).",
            sourceName = "Reddit Public JSON API",
            profileUrl = "https://www.reddit.com/user/$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkGitLab(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://gitlab.com/api/v4/users?username=$safeHandle"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val arr = JSONArray(resp.body)
            if (arr.length() > 0) {
                val obj = arr.getJSONObject(0)
                return DiscoveredAccount(
                    platform = "GitLab",
                    category = PlatformCategory.DEVELOPER_TECH.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = SensitivityLevel.MEDIUM.name,
                    username = obj.optString("username", handle),
                    displayName = obj.optString("name", handle),
                    activitySummary = "حالة الحساب: ${obj.optString("state", "active")}",
                    sourceName = "GitLab Public Users API v4",
                    profileUrl = obj.optString("web_url", "https://gitlab.com/$safeHandle"),
                    avatarUrl = obj.optString("avatar_url", ""),
                    checkedAtEpochMs = now
                )
            }
            return DiscoveredAccount(
                platform = "GitLab",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لم يتم العثور على مستخدم مطابق على GitLab.",
                sourceName = "GitLab Public Users API v4",
                profileUrl = "https://gitlab.com/$safeHandle",
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "GitLab",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = "تحقق مباشرة عبر رابط GitLab.",
            sourceName = "GitLab Public Users API v4",
            profileUrl = "https://gitlab.com/$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkDevTo(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://dev.to/api/users/by_username?url=$safeHandle"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val username = json.optString("username", handle)
            val name = json.optString("name", username)
            val summaryText = json.optString("summary").takeIf { it.isNotBlank() && it != "null" }
            val joined = json.optString("joined_at", "")
            return DiscoveredAccount(
                platform = "DEV Community",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = username,
                displayName = name,
                activitySummary = buildString {
                    if (joined.isNotBlank()) append("تاريخ الانضمام: $joined")
                    if (!summaryText.isNullOrBlank()) append("\n${summaryText.take(120)}")
                }.ifBlank { "حساب منشور ومفعل على DEV Community" },
                sourceName = "DEV Community Public API",
                profileUrl = "https://dev.to/$safeHandle",
                avatarUrl = json.optString("profile_image", ""),
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "DEV Community",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = if (resp.code == 404) AccountStatus.NOT_FOUND.name else AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = if (resp.code == 404) "غير مسجل بهذا المعرّف في DEV." else "تحقق عبر الرابط المباشر.",
            sourceName = "DEV Community Public API",
            profileUrl = "https://dev.to/$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkMastodon(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://mastodon.social/api/v1/accounts/lookup?acct=$safeHandle"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val acct = json.optString("acct", handle)
            val display = json.optString("display_name", acct).ifBlank { acct }
            val followers = json.optInt("followers_count", 0)
            val statuses = json.optInt("statuses_count", 0)
            return DiscoveredAccount(
                platform = "Mastodon",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$acct",
                displayName = display,
                activitySummary = "المنشورات العامة: $statuses • المتابعون: $followers",
                sourceName = "Mastodon Public Lookup API",
                profileUrl = json.optString("url", "https://mastodon.social/@$safeHandle"),
                avatarUrl = json.optString("avatar", ""),
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "Mastodon",
            category = PlatformCategory.SOCIAL_MEDIA.name,
            status = if (resp.code == 404) AccountStatus.NOT_FOUND.name else AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = if (resp.code == 404) "لا يوجد حساب مطابق على خادم mastodon.social." else "تحقق مباشرة من الرابط.",
            sourceName = "Mastodon Public Lookup API",
            profileUrl = "https://mastodon.social/@$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkHackerNews(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://hacker-news.firebaseio.com/v0/user/$safeHandle.json"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank() && resp.body.trim() != "null") {
            val json = JSONObject(resp.body)
            val id = json.optString("id", handle)
            val karma = json.optInt("karma", 0)
            val submittedCount = json.optJSONArray("submitted")?.length() ?: 0
            return DiscoveredAccount(
                platform = "Hacker News",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = id,
                displayName = id,
                activitySummary = "نقاط Karma: $karma • المشاركات العامة: $submittedCount",
                sourceName = "Hacker News Official Firebase API",
                profileUrl = "https://news.ycombinator.com/user?id=$safeHandle",
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "Hacker News",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = AccountStatus.NOT_FOUND.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = "غير موجود في سجل Hacker News العام.",
            sourceName = "Hacker News Official Firebase API",
            profileUrl = "https://news.ycombinator.com/user?id=$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkKeybase(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://keybase.io/_/api/1.0/user/lookup.json?usernames=$safeHandle"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val them = JSONObject(resp.body).optJSONArray("them")
            val first = if (them != null && them.length() > 0 && !them.isNull(0)) them.optJSONObject(0) else null
            if (first != null) {
                val fullName = first.optJSONObject("profile")?.optString("full_name").orEmpty().ifBlank { handle }
                val proofs = first.optJSONObject("proofs_summary")?.optJSONArray("all")?.length() ?: 0
                return DiscoveredAccount(
                    platform = "Keybase",
                    category = PlatformCategory.DEVELOPER_TECH.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = if (proofs > 0) SensitivityLevel.HIGH.name else SensitivityLevel.MEDIUM.name,
                    username = handle,
                    displayName = fullName,
                    activitySummary = "روابط إثبات هوية موثقة عامة: $proofs",
                    sourceName = "Keybase Public User Lookup API",
                    profileUrl = "https://keybase.io/$safeHandle",
                    checkedAtEpochMs = now
                )
            }
        }
        return DiscoveredAccount(
            platform = "Keybase",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = AccountStatus.NOT_FOUND.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = handle,
            displayName = handle,
            activitySummary = "لم يتم العثور على هوية عامة على Keybase.",
            sourceName = "Keybase Public User Lookup API",
            profileUrl = "https://keybase.io/$safeHandle",
            checkedAtEpochMs = now
        )
    }

    private fun checkXTwitter(handle: String, safeHandle: String): DiscoveredAccount {
        val profileUrl = "https://x.com/$safeHandle"
        val oembedUrl = "https://publish.twitter.com/oembed?url=${Uri.encode(profileUrl)}"
        val resp = fetchSimple(oembedUrl, acceptJson = true)
        val now = System.currentTimeMillis()
        return when (resp.code) {
            200 -> {
                val author = try {
                    JSONObject(resp.body.orEmpty()).optString("author_name", handle)
                } catch (_: Exception) {
                    handle
                }
                DiscoveredAccount(
                    platform = "X (Twitter)",
                    category = PlatformCategory.SOCIAL_MEDIA.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = SensitivityLevel.HIGH.name,
                    username = "@$handle",
                    displayName = author,
                    activitySummary = "تم تأكيد وجود ملف عام نشط عبر واجهة X oEmbed الرسمية.",
                    sourceName = "X Official oEmbed API",
                    profileUrl = profileUrl,
                    checkedAtEpochMs = now
                )
            }
            404 -> DiscoveredAccount(
                platform = "X (Twitter)",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = handle,
                activitySummary = "لم تُظهر واجهة X oEmbed ملفاً عاماً لهذا المعرّف؛ يمكنك التأكد يدوياً.",
                sourceName = "X Official oEmbed API",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "X (Twitter)",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$handle",
                displayName = handle,
                activitySummary = "تتطلب المنصة تحققاً مباشراً عبر الرابط (استجابة ${resp.code}).",
                sourceName = "X Official oEmbed Endpoint",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkTikTok(handle: String, safeHandle: String): DiscoveredAccount {
        val profileUrl = "https://www.tiktok.com/@$safeHandle"
        val oembedUrl = "https://www.tiktok.com/oembed?url=${Uri.encode(profileUrl)}"
        val resp = fetchSimple(oembedUrl, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val title = json.optString("title", "").ifBlank { json.optString("author_name", handle) }
            return DiscoveredAccount(
                platform = "TikTok",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = "@$handle",
                displayName = title.ifBlank { "@$handle" },
                activitySummary = "ملف تيك توك متاح علناً عبر واجهة TikTok oEmbed الرسمية.",
                sourceName = "TikTok Official oEmbed API",
                profileUrl = profileUrl,
                avatarUrl = json.optString("thumbnail_url", ""),
                checkedAtEpochMs = now
            )
        }
        return DiscoveredAccount(
            platform = "TikTok",
            category = PlatformCategory.SOCIAL_MEDIA.name,
            status = AccountStatus.REQUIRES_VERIFICATION.name,
            sensitivity = SensitivityLevel.MEDIUM.name,
            username = "@$handle",
            displayName = "@$handle",
            activitySummary = "اضغط 'تحقق من الحساب' لمراجعة توافر الحساب وخصوصية المنشورات على TikTok.",
            sourceName = "TikTok Official oEmbed & Profile Link",
            profileUrl = profileUrl,
            checkedAtEpochMs = now
        )
    }

    private fun checkInstagram(handle: String, safeHandle: String): DiscoveredAccount {
        val profileUrl = "https://www.instagram.com/$safeHandle/"
        val resp = fetchSimple(profileUrl)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        val isLoginWall = resp.code in 300..399 || resp.code == 401 || resp.code == 403 || resp.code == 429 ||
            body.contains("accounts/login", ignoreCase = true)
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Instagram",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = handle,
                activitySummary = "لم يُعثر على صفحة ملف عام بهذا المعرّف.",
                sourceName = "Instagram Public Profile Endpoint",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            resp.code == 200 && !isLoginWall && body.contains("og:title") -> DiscoveredAccount(
                platform = "Instagram",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = "@$handle",
                displayName = extractOgTitle(body) ?: "@$handle",
                activitySummary = "صفحة الملف العام متاحة جزئياً؛ راجع إعدادات الظهور العام.",
                sourceName = "Instagram Public Web Metadata",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Instagram",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "تفرض Instagram بوابة تسجيل دخول للفحص الآلي — استخدم زر 'تحقق من الحساب'.",
                sourceName = "Instagram Web Endpoint (Auth-Gated)",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkFacebook(handle: String, safeHandle: String): DiscoveredAccount {
        val profileUrl = "https://www.facebook.com/$safeHandle"
        val resp = fetchSimple(profileUrl)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Facebook",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لم يُعثر على صفحة عامة مطابقة على Facebook.",
                sourceName = "Facebook Public Web Endpoint",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") && !body.contains("login", ignoreCase = true) -> DiscoveredAccount(
                platform = "Facebook",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = handle,
                displayName = extractOgTitle(body) ?: handle,
                activitySummary = "تم رصد صفحة عامة على فيسبوك — تحقق من منشورات الأصدقاء وإعدادات الخصوصية.",
                sourceName = "Facebook Public Page Metadata",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Facebook",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = handle,
                displayName = handle,
                activitySummary = "تتطلب الواجهة تحققاً مباشراً عبر حسابك على فيسبوك.",
                sourceName = "Facebook Public Endpoint (Redirect/Gate)",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkLinkedIn(handle: String, safeHandle: String): DiscoveredAccount {
        val profileUrl = "https://www.linkedin.com/in/$safeHandle"
        val resp = fetchSimple(profileUrl)
        val now = System.currentTimeMillis()
        return when (resp.code) {
            404 -> DiscoveredAccount(
                platform = "LinkedIn",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لم يُعثر على رابط ملف مهني مطابق.",
                sourceName = "LinkedIn Public Profile Endpoint",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            200 -> DiscoveredAccount(
                platform = "LinkedIn",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = handle,
                displayName = extractOgTitle(resp.body.orEmpty()) ?: handle,
                activitySummary = "ملف مهني عام ظاهر لمحركات البحث.",
                sourceName = "LinkedIn Public Profile Metadata",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "LinkedIn",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = handle,
                displayName = handle,
                activitySummary = "تحمي LinkedIn ملفاتها بقيود جلسة (${resp.code}) — اضغط 'تحقق من الحساب'.",
                sourceName = "LinkedIn Public Endpoint (Authwall)",
                profileUrl = profileUrl,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkTelegram(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://t.me/$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        val hasTitle = body.contains("tgme_page_title")
        val isMissing = body.contains("If you have <strong>Telegram</strong>, you can contact") && !body.contains("tgme_page_extra")
        return if (resp.code == 200 && hasTitle && !isMissing) {
            DiscoveredAccount(
                platform = "Telegram",
                category = PlatformCategory.MESSAGING_WEB.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = "@$handle",
                displayName = extractOgTitle(body) ?: "@$handle",
                activitySummary = "حساب أو قناة تيليجرام عامة متاحة عبر الرابط المباشر.",
                sourceName = "Telegram t.me Public Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        } else {
            DiscoveredAccount(
                platform = "Telegram",
                category = PlatformCategory.MESSAGING_WEB.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "لا توجد صفحة عامة نشطة لهذا المعرّف على تيليجرام.",
                sourceName = "Telegram t.me Public Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkYouTube(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://www.youtube.com/@$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        return when (resp.code) {
            200 -> DiscoveredAccount(
                platform = "YouTube",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$handle",
                displayName = extractOgTitle(resp.body.orEmpty()) ?: "@$handle",
                activitySummary = "قناة يوتيوب عامة مرتبطة بهذا المعرّف.",
                sourceName = "YouTube Handle Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            404 -> DiscoveredAccount(
                platform = "YouTube",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "لا توجد قناة يوتيوب بهذا المعرّف.",
                sourceName = "YouTube Handle Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "YouTube",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "تحقق مباشرة من الرابط.",
                sourceName = "YouTube Handle Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkSnapchat(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://www.snapchat.com/add/$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Snapchat",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لا يوجد ملف Snap عام مطابق لهذا المعرّف.",
                sourceName = "Snapchat Public Add Link",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") && !body.contains("Page Not Found", ignoreCase = true) -> DiscoveredAccount(
                platform = "Snapchat",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = handle,
                displayName = extractOgTitle(body) ?: handle,
                activitySummary = "ملف Snapchat عام متاح عبر رابط الإضافة المباشر.",
                sourceName = "Snapchat Public Profile Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Snapchat",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = handle,
                displayName = handle,
                activitySummary = "اضغط 'تحقق من الحساب' لمراجعة رابط الإضافة على Snapchat.",
                sourceName = "Snapchat Public Add Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkPinterest(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://www.pinterest.com/$safeHandle/"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Pinterest",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لا توجد لوحات أو ملف عام على Pinterest بهذا المعرّف.",
                sourceName = "Pinterest Public Profile Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") -> DiscoveredAccount(
                platform = "Pinterest",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = handle,
                displayName = extractOgTitle(body) ?: handle,
                activitySummary = "ملف ولوحات Pinterest عامة ظاهرة في الويب.",
                sourceName = "Pinterest Public Web Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Pinterest",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "تحقق مباشرة من توفر الحساب على Pinterest.",
                sourceName = "Pinterest Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkLinktree(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://linktr.ee/$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Linktree",
                category = PlatformCategory.MESSAGING_WEB.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = handle,
                displayName = handle,
                activitySummary = "لا توجد صفحة روابط Linktree عامة بهذا المعرّف.",
                sourceName = "Linktree Public Bio Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") && !body.contains("The page you’re looking for doesn’t exist", ignoreCase = true) -> DiscoveredAccount(
                platform = "Linktree",
                category = PlatformCategory.MESSAGING_WEB.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = handle,
                displayName = extractOgTitle(body) ?: handle,
                activitySummary = "صفحة Linktree نشطة وقد تجمع روابط بقية حسابات التواصل في مكان واحد.",
                sourceName = "Linktree Public Page Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Linktree",
                category = PlatformCategory.MESSAGING_WEB.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = handle,
                displayName = handle,
                activitySummary = "اضغط 'تحقق من الحساب' لمراجعة صفحة Linktree.",
                sourceName = "Linktree Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkMedium(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://medium.com/@$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Medium",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = handle,
                activitySummary = "لا يوجد ملف مقالات عام على Medium بهذا المعرّف.",
                sourceName = "Medium Public Profile Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") -> DiscoveredAccount(
                platform = "Medium",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$handle",
                displayName = extractOgTitle(body) ?: "@$handle",
                activitySummary = "حساب كاتب أو قارئ ظاهر علناً على Medium.",
                sourceName = "Medium Public Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Medium",
                category = PlatformCategory.DEVELOPER_TECH.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "تتطلب الواجهة تحققاً مباشراً عبر المتصفح.",
                sourceName = "Medium Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkThreads(handle: String, safeHandle: String): DiscoveredAccount {
        val url = "https://www.threads.net/@$safeHandle"
        val resp = fetchSimple(url)
        val now = System.currentTimeMillis()
        val body = resp.body.orEmpty()
        return when {
            resp.code == 404 -> DiscoveredAccount(
                platform = "Threads",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.NOT_FOUND.name,
                sensitivity = SensitivityLevel.LOW.name,
                username = "@$handle",
                displayName = handle,
                activitySummary = "لم يُعثر على ملف Threads عام لهذا المعرّف.",
                sourceName = "Threads Public Profile Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            resp.code == 200 && body.contains("og:title") -> DiscoveredAccount(
                platform = "Threads",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.FOUND.name,
                sensitivity = SensitivityLevel.HIGH.name,
                username = "@$handle",
                displayName = extractOgTitle(body) ?: "@$handle",
                activitySummary = "ملف Threads عام ظاهر للجمهور عبر المتصفح.",
                sourceName = "Threads Public Web Metadata",
                profileUrl = url,
                checkedAtEpochMs = now
            )
            else -> DiscoveredAccount(
                platform = "Threads",
                category = PlatformCategory.SOCIAL_MEDIA.name,
                status = AccountStatus.REQUIRES_VERIFICATION.name,
                sensitivity = SensitivityLevel.MEDIUM.name,
                username = "@$handle",
                displayName = "@$handle",
                activitySummary = "اضغط 'تحقق من الحساب' لمراجعة توافر الملف على Threads.",
                sourceName = "Threads Public Endpoint",
                profileUrl = url,
                checkedAtEpochMs = now
            )
        }
    }

    private fun checkGravatar(email: String): DiscoveredAccount {
        val hash = md5(email.trim().lowercase())
        val apiUrl = "https://en.gravatar.com/$hash.json"
        val resp = fetchSimple(apiUrl, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val entry = JSONObject(resp.body).optJSONArray("entry")?.optJSONObject(0)
            if (entry != null) {
                val prefUser = entry.optString("preferredUsername", email.substringBefore("@"))
                val display = entry.optString("displayName", prefUser)
                val about = entry.optString("aboutMe", "")
                val avatar = entry.optString("thumbnailUrl", "")
                val profileUrl = entry.optString("profileUrl", "https://gravatar.com/$hash")
                val accountsArr = entry.optJSONArray("accounts")
                val linkedCount = accountsArr?.length() ?: 0
                val summary = buildString {
                    append("ملف Gravatar مرتبط بالبريد الإلكتروني")
                    if (linkedCount > 0) append(" • حسابات مرتبطة: $linkedCount")
                    if (about.isNotBlank()) append("\n${about.take(120)}")
                }
                return DiscoveredAccount(
                    platform = "Gravatar",
                    category = PlatformCategory.BREACH_IDENTITY.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = if (linkedCount > 0) SensitivityLevel.HIGH.name else SensitivityLevel.MEDIUM.name,
                    username = prefUser,
                    displayName = display,
                    activitySummary = summary,
                    sourceName = "Gravatar Official MD5 Profile API",
                    profileUrl = profileUrl,
                    avatarUrl = avatar,
                    checkedAtEpochMs = now
                )
            }
        }
        return DiscoveredAccount(
            platform = "Gravatar",
            category = PlatformCategory.BREACH_IDENTITY.name,
            status = AccountStatus.NOT_FOUND.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = email.substringBefore("@"),
            displayName = email,
            activitySummary = "لا يوجد ملف عام مرتبط بهذا البريد على Gravatar.",
            sourceName = "Gravatar Official MD5 Profile API",
            profileUrl = "https://gravatar.com/$hash",
            checkedAtEpochMs = now
        )
    }

    private fun checkXposedOrNot(email: String, safeEmail: String): DiscoveredAccount {
        val url = "https://api.xposedornot.com/v1/check-email/$safeEmail"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val breachesOuter = json.optJSONArray("breaches")
            val breachList = mutableListOf<String>()
            if (breachesOuter != null && breachesOuter.length() > 0) {
                val inner = breachesOuter.optJSONArray(0)
                if (inner != null) {
                    for (i in 0 until inner.length()) {
                        breachList.add(inner.optString(i))
                    }
                }
            }
            if (breachList.isNotEmpty()) {
                val preview = breachList.take(5).joinToString("، ")
                return DiscoveredAccount(
                    platform = "XposedOrNot (التسريبات)",
                    category = PlatformCategory.BREACH_IDENTITY.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = SensitivityLevel.CRITICAL.name,
                    username = email,
                    displayName = "تم رصد ${breachList.size} تسريب بيانات",
                    activitySummary = "ظهر البريد في تسريبات عامة معروفة: $preview",
                    sourceName = "XposedOrNot Public Breach API v1",
                    profileUrl = "https://xposedornot.com/xposed#$safeEmail",
                    checkedAtEpochMs = now
                )
            }
        }
        return DiscoveredAccount(
            platform = "XposedOrNot (التسريبات)",
            category = PlatformCategory.BREACH_IDENTITY.name,
            status = AccountStatus.NOT_FOUND.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = email,
            displayName = "لم يتم رصد تسريبات",
            activitySummary = "لم يظهر هذا البريد في قواعد بيانات التسريبات العامة المفحوصة.",
            sourceName = "XposedOrNot Public Breach API v1",
            profileUrl = "https://xposedornot.com/",
            checkedAtEpochMs = now
        )
    }

    private fun checkGitHubByEmail(email: String, safeEmail: String): DiscoveredAccount {
        val url = "https://api.github.com/search/users?q=$safeEmail+in:email"
        val resp = fetchSimple(url, acceptJson = true)
        val now = System.currentTimeMillis()
        if (resp.code == 200 && !resp.body.isNullOrBlank()) {
            val json = JSONObject(resp.body)
            val items = json.optJSONArray("items")
            if (items != null && items.length() > 0) {
                val first = items.getJSONObject(0)
                val login = first.optString("login", email.substringBefore("@"))
                return DiscoveredAccount(
                    platform = "GitHub (البريد المكشوف)",
                    category = PlatformCategory.DEVELOPER_TECH.name,
                    status = AccountStatus.FOUND.name,
                    sensitivity = SensitivityLevel.HIGH.name,
                    username = login,
                    displayName = login,
                    activitySummary = "البريد الإلكتروني ظاهر علناً ضمن حساب GitHub: @$login",
                    sourceName = "GitHub Public User Search API",
                    profileUrl = first.optString("html_url", "https://github.com/$login"),
                    avatarUrl = first.optString("avatar_url", ""),
                    checkedAtEpochMs = now
                )
            }
        }
        return DiscoveredAccount(
            platform = "GitHub (البريد المكشوف)",
            category = PlatformCategory.DEVELOPER_TECH.name,
            status = AccountStatus.NOT_FOUND.name,
            sensitivity = SensitivityLevel.LOW.name,
            username = email.substringBefore("@"),
            displayName = email,
            activitySummary = "البريد غير مكشوف علناً في بحث مستخدمي GitHub.",
            sourceName = "GitHub Public User Search API",
            profileUrl = "https://github.com/settings/emails",
            checkedAtEpochMs = now
        )
    }

    private data class HttpFetchResult(val code: Int, val body: String?)

    private fun fetchSimple(url: String, acceptJson: Boolean = false): HttpFetchResult {
        val requestBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
        if (acceptJson) {
            requestBuilder.header("Accept", "application/json")
        } else {
            requestBuilder.header("Accept", "text/html,application/xhtml+xml")
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string()?.take(32_000)
            return HttpFetchResult(response.code, rawBody)
        }
    }

    private fun extractOgTitle(html: String): String? {
        val regex = Regex("""<meta\s+(?:property|name)=["']og:title["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val match = regex.find(html)?.groupValues?.getOrNull(1)?.trim()
        return match?.takeIf { it.isNotBlank() && !it.equals("Instagram", true) && !it.equals("Facebook", true) }
    }

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun defaultUrlForPlatform(platform: String, safeHandle: String): String = when {
        platform.contains("GitHub") -> "https://github.com/$safeHandle"
        platform.contains("Reddit") -> "https://www.reddit.com/user/$safeHandle"
        platform.contains("GitLab") -> "https://gitlab.com/$safeHandle"
        platform.contains("DEV") -> "https://dev.to/$safeHandle"
        platform.contains("Mastodon") -> "https://mastodon.social/@$safeHandle"
        platform.contains("Hacker News") -> "https://news.ycombinator.com/user?id=$safeHandle"
        platform.contains("Keybase") -> "https://keybase.io/$safeHandle"
        platform.contains("Twitter") || platform.startsWith("X") -> "https://x.com/$safeHandle"
        platform.contains("TikTok") -> "https://www.tiktok.com/@$safeHandle"
        platform.contains("Instagram") -> "https://www.instagram.com/$safeHandle/"
        platform.contains("Facebook") -> "https://www.facebook.com/$safeHandle"
        platform.contains("LinkedIn") -> "https://www.linkedin.com/in/$safeHandle"
        platform.contains("Telegram") -> "https://t.me/$safeHandle"
        platform.contains("YouTube") -> "https://www.youtube.com/@$safeHandle"
        platform.contains("Snapchat") -> "https://www.snapchat.com/add/$safeHandle"
        platform.contains("Pinterest") -> "https://www.pinterest.com/$safeHandle/"
        platform.contains("Linktree") -> "https://linktr.ee/$safeHandle"
        platform.contains("Medium") -> "https://medium.com/@$safeHandle"
        platform.contains("Threads") -> "https://www.threads.net/@$safeHandle"
        platform.contains("Truecaller") -> "https://www.truecaller.com/search/global/$safeHandle"
        platform.contains("Signal") -> "https://support.signal.org/"
        else -> "https://duckduckgo.com/?q=$safeHandle"
    }
}
