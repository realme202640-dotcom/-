package com.example.repository

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ScanRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ScanRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google للوصول إلى السجل.")
    }

    fun observeScans(userId: String): Flow<List<ScanRecord>> = flow {
        val currentUid = requireUserId()
        check(currentUid == userId) { "تبدل الحساب النشط؛ تم إيقاف الاستماع." }
        val path = "users/$userId/scans"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("scans")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScanRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveScan(scan: ScanRecord): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً"))
        val docRef = db.collection("users").document(uid).collection("scans").document()
        val path = docRef.path
        return try {
            require(scan.identifier.trim().length in 1..160) { "طول المعرّف غير صالح" }
            val payload = scan.toCreateMap(uid)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateScanAiInsights(
        userId: String,
        scanId: String,
        summary: String,
        patterns: String,
        recommendations: List<String>
    ): Result<Unit> {
        val path = "users/$userId/scans/$scanId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "رفض تعديل بيانات مستخدم آخر" }
            require(scanId.isNotBlank()) { "معرّف الفحص غير صالح" }
            val docRef = db.collection("users").document(uid).collection("scans").document(scanId)
            docRef.update(
                mapOf(
                    "aiSummary" to summary.take(4000),
                    "aiPatterns" to patterns.take(2000),
                    "aiRecommendations" to recommendations.take(15).map { it.take(300) },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScan(userId: String, scanId: String): Result<Unit> {
        val path = "users/$userId/scans/$scanId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "رفض حذف بيانات مستخدم آخر" }
            require(scanId.isNotBlank()) { "معرّف الفحص غير صالح" }
            db.collection("users")
                .document(uid)
                .collection("scans")
                .document(scanId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
