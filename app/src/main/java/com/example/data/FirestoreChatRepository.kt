package com.example.data

import android.content.Context
import com.example.R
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

class FirestoreChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : ChatRepository {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    override fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun ensureProfile(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "Sir" }.take(100)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredLanguage" to AssistantLanguage.AUTO.code,
                    "voiceOutputEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updatePreferences(
        userId: String,
        preferredLanguage: AssistantLanguage,
        voiceOutputEnabled: Boolean,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "preferredLanguage" to preferredLanguage.code,
                    "voiceOutputEnabled" to voiceOutputEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    override fun observeSessions(userId: String): Flow<List<ChatSession>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/sessions"
        emitAll(
            db.collection("users").document(uid).collection("sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        require(sessionId.isNotBlank()) { "Session ID must not be blank" }
        val path = "users/$uid/sessions/$sessionId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("sessions").document(sessionId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun createSession(
        userId: String,
        title: String,
        language: AssistantLanguage,
        greetingText: String,
    ): Result<String> {
        var docPath = "users/$userId/sessions"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().ifBlank { "Command Session" }.take(120)
            val safeGreeting = greetingText.trim().ifBlank {
                "Hello Sir, DHONI is online. How can I help you?"
            }.take(20000)

            val sessionRef = db.collection("users").document(uid).collection("sessions").document()
            val sessionId = sessionRef.id
            docPath = sessionRef.path

            val sessionPayload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "language" to language.code,
                "lastMessagePreview" to safeGreeting.take(300),
                "messageCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            sessionRef.set(sessionPayload).await()

            val greetingRef = sessionRef.collection("messages").document()
            val greetingPayload = mapOf(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to ChatMessage.ROLE_ASSISTANT,
                "content" to safeGreeting,
                "language" to AssistantLanguage.EN.code,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            greetingRef.set(greetingPayload).await()

            Result.success(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: String,
        content: String,
        language: AssistantLanguage,
        action: DeviceAction?,
        updatedSessionTitle: String?,
        newMessageCount: Long,
    ): Result<Unit> {
        var docPath = "users/$userId/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val safeContent = content.trim().take(20000)
            require(safeContent.isNotEmpty()) { "Message content cannot be blank" }
            val validRole = if (role == ChatMessage.ROLE_USER) {
                ChatMessage.ROLE_USER
            } else {
                ChatMessage.ROLE_ASSISTANT
            }

            val sessionRef = db.collection("users").document(uid)
                .collection("sessions").document(sessionId)
            val msgRef = sessionRef.collection("messages").document()
            docPath = msgRef.path

            val rawMessageMap = mapOf<String, Any?>(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to validRole,
                "content" to safeContent,
                "language" to language.code,
                "actionType" to action?.type?.take(64)?.takeIf { it.isNotBlank() },
                "actionLabel" to action?.label?.take(120)?.takeIf { it.isNotBlank() },
                "actionPayload" to action?.payload?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            msgRef.set(rawMessageMap).await()

            val clampedCount = newMessageCount.coerceIn(0L, 10000L)
            val preview = safeContent.replace("\n", " ").take(300)
            val updateMap = if (!updatedSessionTitle.isNullOrBlank()) {
                mapOf(
                    "title" to updatedSessionTitle.trim().take(120),
                    "language" to language.code,
                    "lastMessagePreview" to preview,
                    "messageCount" to clampedCount,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            } else {
                mapOf(
                    "lastMessagePreview" to preview,
                    "messageCount" to clampedCount,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            }
            sessionRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun renameSession(
        userId: String,
        sessionId: String,
        newTitle: String,
        language: AssistantLanguage,
    ): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val safeTitle = newTitle.trim().take(120)
            require(safeTitle.isNotEmpty()) { "Session title cannot be empty" }
            db.collection("users").document(uid)
                .collection("sessions").document(sessionId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "language" to language.code,
                        "updatedAt" to FieldValue.serverTimestamp(),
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

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID cannot be blank" }
            val sessionRef = db.collection("users").document(uid)
                .collection("sessions").document(sessionId)

            val messagesSnapshot = sessionRef.collection("messages").get().await()
            messagesSnapshot.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            sessionRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
