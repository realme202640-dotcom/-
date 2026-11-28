package com.example.ai

import android.net.Uri
import android.util.Log
import com.example.model.AccountStatus
import com.example.model.AiAnalysisResult
import com.example.model.AiSearchAssistResult
import com.example.model.AiSearchQuery
import com.example.model.IdentifierType
import com.example.model.PostPrivacyCheckResult
import com.example.model.ScanRecord
import com.example.model.SensitivityLevel
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiPrivacyAnalyzer"

class GeminiPrivacyAnalyzer {

    private val scanAnalysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Arabic summary of digital footprint exposure and public activity risks."),
            "patterns" to Schema.string(description = "Arabic analysis of recurring username/account patterns across platforms and scan history."),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 concrete Arabic privacy hardening recommendations tailored to the discovered platforms."
            )
        )
    )

    private val postCheckSchema = Schema.obj(
        properties = mapOf(
            "riskLevel" to Schema.enumeration(
                values = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW"),
                description = "Overall privacy sensitivity level of the draft post or shared text."
            ),
            "findings" to Schema.array(
                items = Schema.string(),
                description = "Specific privacy risks or personal/friend details exposed in the text (Arabic)."
            ),
            "saferRewrite" to Schema.string(
                description = "A safer Arabic version of the text with sensitive details redacted or generalized."
            ),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "Actionable privacy tips before publishing or sharing with friends (Arabic)."
            )
        )
    )

    private val searchAssistSchema = Schema.obj(
        properties = mapOf(
            "detectedSummary" to Schema.string(description = "Brief Arabic analysis of the identifier format and likely digital footprint surface across web platforms and mobile apps."),
            "suggestedHandles" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 realistic username/alias permutations derived from the input (without spaces or @) for direct platform lookup, or empty if phone number has no handle clue."
            ),
            "recommendedApps" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 key platforms and mobile apps where this type of identifier is most commonly searchable or exposed."
            ),
            "smartQueries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short Arabic title of the search query."),
                        "query" to Schema.string(description = "Safe, focused web search query string using the identifier.")
                    )
                ),
                description = "3 to 4 practical web/OSINT search queries to help the user locate public mentions or profiles."
            )
        )
    )

    private val scanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scanAnalysisSchema
            }
        )
    }

    private val postGuardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = postCheckSchema
            }
        )
    }

    private val searchAssistModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchAssistSchema
            }
        )
    }

    suspend fun analyzeScanAndHistory(
        scan: ScanRecord,
        recentHistory: List<ScanRecord>
    ): Result<AiAnalysisResult> {
        return try {
            val foundDetails = scan.accounts
                .filter { it.statusEnum() == AccountStatus.FOUND || it.statusEnum() == AccountStatus.REQUIRES_VERIFICATION }
                .joinToString("\n") { acc ->
                    "- ${acc.platform} | الحالة: ${acc.statusEnum().labelAr} | الحساسية: ${acc.sensitivityEnum().labelAr} | المعرّف: ${acc.username} | النشاط: ${acc.activitySummary.replace("\n", " ")}"
                }

            val historySnippet = recentHistory
                .take(8)
                .joinToString("\n") { prev ->
                    "- المعرّف: ${prev.identifier} (${prev.identifierTypeEnum().labelAr}) | الدرجة: ${prev.exposureScore}/100 | مكتشف: ${prev.foundCount}/${prev.totalChecked} | اسم المستخدم الأساسي: ${prev.primaryUsername}"
                }

            val prompt = """
                أنت مستشار خبير في الخصوصية والأمن الرقمي. حلل نتائج الفحص الرقمي الحقيقية التالية باللغة العربية بدقة وموضوعية دون مبالغة أو اختلاق بيانات غير موجودة:

                بيانات الفحص الحالي:
                - المعرّف المفحوص: ${scan.identifier} (${scan.identifierTypeEnum().labelAr})
                - اسم المستخدم الأساسي: ${scan.primaryUsername}
                - درجة التعرض الرقمي: ${scan.exposureScore}/100 (${scan.sensitivityEnum().labelAr})
                - إجمالي المنصات المفحوصة: ${scan.totalChecked} | المكتشفة: ${scan.foundCount} | تتطلب تحققاً: ${scan.verifyCount}

                تفاصيل المنصات:
                $foundDetails

                ملخص سجل الفحوصات السابقة للمستخدم (لاكتشاف الأنماط):
                ${historySnippet.ifBlank { "لا يوجد سجل فحوصات سابقة بعد." }}

                المطلوب في JSON:
                1. summary: ملخص واضح لحالة البصمة الرقمية والنشاط العام الظاهر.
                2. patterns: تحليل الأنماط المتكررة (مثل إعادة استخدام نفس اسم المستخدم عبر المنصات، أو تركز التعرض على منصات معينة، أو تغير التعرض عبر الزمن).
                3. recommendations: قائمة من 4 إلى 6 توصيات عملية مخصصة للمنصات المكتشفة لتعزيز الخصوصية وحماية الحسابات.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                scanModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("استجابة الذكاء الاصطناعي فارغة")
            val json = JSONObject(raw)
            val summary = json.getString("summary")
            val patterns = json.getString("patterns")
            val recArray = json.getJSONArray("recommendations")
            val recs = (0 until recArray.length()).mapNotNull {
                recArray.optString(it).takeIf { s -> s.isNotBlank() }
            }
            Result.success(AiAnalysisResult(summary, patterns, recs))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out", e)
            Result.failure(Exception("انتهت مهلة تحليل الذكاء الاصطناعي (60 ثانية). حاول مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed", e)
            Result.failure(Exception(e.localizedMessage ?: "تعذر إتمام تحليل الذكاء الاصطناعي"))
        }
    }

    suspend fun analyzePostPrivacyRisk(draftText: String): Result<PostPrivacyCheckResult> {
        return try {
            require(draftText.isNotBlank()) { "أدخل نص المنشور أو المحادثة للفحص" }
            val prompt = """
                أنت حارس خصوصية بالذكاء الاصطناعي. يفحص المستخدم النص التالي قبل نشره أو مشاركته مع الأصدقاء على منصات التواصل الاجتماعي للتأكد من عدم كشف بيانات شخصية حساسة (أرقام هواتف، بريد إلكتروني، موقع جغرافي دقيق، معلومات عمل أو سفر، أسماء أصدقاء دون إذن، أو تلميحات أمنية).

                النص المراد فحصه:
                \"\"\"
                ${draftText.take(2500)}
                \"\"\"

                أعد التحليل باللغة العربية بصيغة JSON تتضمن:
                - riskLevel: مستوى الحساسية (CRITICAL, HIGH, MEDIUM, LOW)
                - findings: قائمة بالعناصر الحساسة أو مخاطر الخصوصية المكتشفة في النص
                - saferRewrite: صياغة بديلة أكثر أماناً تحافظ على المعنى دون كشف البيانات الحساسة
                - recommendations: نصائح مختصرة قبل النشر
            """.trimIndent()

            val response = withTimeout(60_000L) {
                postGuardModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("استجابة الذكاء الاصطناعي فارغة")
            val json = JSONObject(raw)
            val risk = SensitivityLevel.fromRaw(json.optString("riskLevel", "LOW"))
            val findingsArr = json.optJSONArray("findings")
            val findings = if (findingsArr != null) {
                (0 until findingsArr.length()).mapNotNull { findingsArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()
            val safer = json.optString("saferRewrite", "")
            val recArr = json.optJSONArray("recommendations")
            val recs = if (recArr != null) {
                (0 until recArr.length()).mapNotNull { recArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()

            Result.success(PostPrivacyCheckResult(risk, findings, safer, recs))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Post privacy check timed out", e)
            Result.failure(Exception("انتهت مهلة فحص الخصوصية. حاول مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Post privacy check failed", e)
            Result.failure(Exception(e.localizedMessage ?: "فشل فحص النص بالذكاء الاصطناعي"))
        }
    }

    suspend fun generateSearchAssist(
        identifier: String,
        type: IdentifierType
    ): Result<AiSearchAssistResult> {
        return try {
            val trimmed = identifier.trim()
            require(trimmed.isNotBlank()) { "يرجى إدخال رقم هاتف أو بريد إلكتروني أو اسم مستخدم" }

            val prompt = """
                أنت مساعد بحث رقمي (OSINT) ذكي باللغة العربية تساعد المستخدم في العثور على حساباته أو فحص ظهوره عبر منصات الإنترنت وتطبيقات التواصل بسهولة وأمان.
                المعرّف المدخل: "$trimmed"
                النوع: ${type.labelAr} (${type.name})

                المطلوب في JSON:
                1. detectedSummary: شرح مختصر (سطران) لطبيعة هذا المعرّف وأين يظهر عادةً في الويب والتطبيقات (دون اختلاق حسابات غير مفحوصة).
                2. suggestedHandles: قائمة من 3 إلى 6 صيغ أو بدائل محتملة لاسم المستخدم مشتقة منطقياً من المعرّف نفسه (مثلاً للبريد: الاسم قبل @ مع إزالة النقاط أو استبدالها بشرطة سفلية؛ لاسم المستخدم: صيغ شائعة قريبة؛ ولرقم الهاتف: اتركها فارغة أو صيغ بحث رقمية قصيرة فقط إن لم يتضمن اسماً). يجب ألا تحتوي الصيغ على مسافات أو رمز @.
                3. recommendedApps: قائمة من 4 إلى 6 منصات وتطبيقات أنسب للبحث بهذا المعرّف (مثل Telegram, WhatsApp, X, Instagram, TikTok, Snapchat, LinkedIn, GitHub, Gravatar).
                4. smartQueries: 3 إلى 4 استعلامات بحث ذكية ومفيدة (عنوان عربي مختصر + نص استعلام بحث ويب جاهز) تساعد المستخدم على التحقق السريع في محركات البحث العامة.
            """.trimIndent()

            val response = withTimeout(45_000L) {
                searchAssistModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("استجابة الذكاء الاصطناعي فارغة")
            val json = JSONObject(raw)
            val summary = json.optString("detectedSummary", "")
            val handlesArr = json.optJSONArray("suggestedHandles")
            val handles = if (handlesArr != null) {
                (0 until handlesArr.length()).mapNotNull {
                    handlesArr.optString(it).trim().removePrefix("@").replace(" ", "")
                        .takeIf { h -> h.length in 2..40 }
                }.distinct()
            } else emptyList()

            val appsArr = json.optJSONArray("recommendedApps")
            val apps = if (appsArr != null) {
                (0 until appsArr.length()).mapNotNull {
                    appsArr.optString(it).trim().takeIf { s -> s.isNotBlank() }
                }.distinct()
            } else emptyList()

            val queriesArr = json.optJSONArray("smartQueries")
            val queries = if (queriesArr != null) {
                (0 until queriesArr.length()).mapNotNull { idx ->
                    val obj = queriesArr.optJSONObject(idx) ?: return@mapNotNull null
                    val title = obj.optString("title").trim()
                    val q = obj.optString("query").trim()
                    if (title.isNotBlank() && q.isNotBlank()) {
                        AiSearchQuery(
                            title = title,
                            query = q,
                            searchUrl = "https://duckduckgo.com/?q=${Uri.encode(q)}"
                        )
                    } else null
                }
            } else emptyList()

            Result.success(
                AiSearchAssistResult(
                    detectedSummary = summary,
                    suggestedHandles = handles,
                    recommendedApps = apps,
                    smartQueries = queries
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Search assist timed out", e)
            Result.failure(Exception("انتهت مهلة مساعد البحث الذكي. حاول مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Search assist failed", e)
            Result.failure(Exception(e.localizedMessage ?: "تعذر تشغيل مساعد البحث الذكي"))
        }
    }
}
