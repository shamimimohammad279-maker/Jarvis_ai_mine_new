package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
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

class JarvisFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("کاربر باید با حساب گوگل وارد شده باشد.")
    }

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt?.seconds ?: 0L })
                }
                .catch { error ->
                    val fsError = findFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        require(conversationId.isNotBlank())
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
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
                    val fsError = findFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePrompts(): Flow<List<QuickPrompt>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/prompts"
        emitAll(
            db.collection("users").document(uid).collection("prompts")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuickPrompt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = findFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScreenLogs(): Flow<List<ScreenActionLog>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/screenLogs"
        emitAll(
            db.collection("users").document(uid).collection("screenLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScreenActionLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = findFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncUserProfile(
        displayName: String,
        email: String,
        settings: LocalSettings
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val snapshot = ref.get().await()
            val safeLang = settings.preferredLanguage.takeIf { it in listOf("fa", "en", "auto") } ?: "fa"
            val safeDepth = settings.thinkingDepth.name.takeIf { it in listOf("LOW", "MEDIUM", "HIGH") } ?: "LOW"
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.take(120),
                    "email" to email.take(254),
                    "personaName" to settings.personaName.ifBlank { "جارویس" }.take(80),
                    "systemPrompt" to settings.systemPrompt.take(4000),
                    "preferredLanguage" to safeLang,
                    "voiceSpeed" to settings.voiceSpeed.toDouble().coerceIn(0.5, 2.0),
                    "voicePitch" to settings.voicePitch.toDouble().coerceIn(0.5, 2.0),
                    "autoSpeak" to settings.autoSpeak,
                    "thinkingDepth" to safeDepth,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to displayName.take(120),
                    "email" to email.take(254),
                    "personaName" to settings.personaName.ifBlank { "جارویس" }.take(80),
                    "systemPrompt" to settings.systemPrompt.take(4000),
                    "preferredLanguage" to safeLang,
                    "voiceSpeed" to settings.voiceSpeed.toDouble().coerceIn(0.5, 2.0),
                    "voicePitch" to settings.voicePitch.toDouble().coerceIn(0.5, 2.0),
                    "autoSpeak" to settings.autoSpeak,
                    "thinkingDepth" to safeDepth,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createConversation(title: String, modelLabel: String): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("conversations").document()
            docPath = docRef.path
            val safeTitle = title.trim().ifBlank { "گفتگوی جدید" }.take(120)
            val safeModel = modelLabel.trim().ifBlank { "gemini-4-hydrogen" }.take(80)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "modelLabel" to safeModel,
                "lastMessagePreview" to "",
                "messageCount" to 0L,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMeta(
        conversationId: String,
        title: String? = null,
        modelLabel: String? = null,
        lastPreview: String? = null,
        messageCount: Long? = null,
        pinned: Boolean? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("conversations").document(conversationId)
            docPath = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            title?.let { updates["title"] = it.trim().ifBlank { "گفتگوی جدید" }.take(120) }
            modelLabel?.let { updates["modelLabel"] = it.trim().ifBlank { "gemini" }.take(80) }
            lastPreview?.let { updates["lastMessagePreview"] = it.take(240) }
            messageCount?.let { updates["messageCount"] = it.coerceIn(0L, 10000L) }
            pinned?.let { updates["pinned"] = it }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid).collection("conversations").document(conversationId)
            docPath = convRef.path
            val msgs = convRef.collection("messages").get().await()
            msgs.documents.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        text: String,
        providerTag: String,
        attachmentName: String? = null,
        attachmentMime: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val safeRole = role.takeIf { it in listOf("user", "model", "system") } ?: "user"
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document()
            docPath = docRef.path
            val rawPayload = mapOf<String, Any?>(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to safeRole,
                "text" to text.take(16000),
                "attachmentName" to attachmentName?.take(200)?.takeIf { it.isNotBlank() },
                "attachmentMime" to attachmentMime?.take(100)?.takeIf { it.isNotBlank() },
                "providerTag" to providerTag.take(80),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(rawPayload.filterValues { it != null }).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addPrompt(title: String, instruction: String, category: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/prompts"
        return try {
            val uid = requireUserId()
            val safeCat = category.takeIf { it in listOf("chat", "code", "file", "screen", "voice") } ?: "chat"
            val docRef = db.collection("users").document(uid).collection("prompts").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "دستور سریع" }.take(80),
                    "instruction" to instruction.trim().take(2000),
                    "category" to safeCat,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePrompt(promptId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/prompts/$promptId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("prompts").document(promptId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logScreenAction(
        actionType: String,
        summary: String,
        succeeded: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/screenLogs"
        return try {
            val uid = requireUserId()
            val safeAction = actionType.takeIf {
                it in listOf("tap", "swipe", "type", "scroll", "global", "capture", "open_app")
            } ?: "tap"
            val ref = db.collection("users").document(uid).collection("screenLogs").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "actionType" to safeAction,
                    "summary" to summary.trim().ifBlank { "Screen action" }.take(300),
                    "succeeded" to succeeded,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun findFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
