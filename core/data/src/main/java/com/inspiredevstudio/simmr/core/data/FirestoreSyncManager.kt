package com.inspiredevstudio.simmr.core.data

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.inspiredevstudio.simmr.core.model.AppConstants
import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.core.model.CookingSessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Mirrors the iOS sync contract: local storage remains authoritative and the
 * app works signed out. Sign-in restores only missing local data, then pushes
 * the complete local snapshot. Later local saves are uploaded best-effort.
 */
class FirestoreSyncManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val firestore = FirebaseFirestore.getInstance()
    private val firebaseAuth = FirebaseAuth.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun handleSignIn(user: FirebaseUser) {
        restoreFromFirestoreIfNeeded(user.uid)
        performInitialSync(user)
    }

    suspend fun restoreThenSyncCurrentUser() {
        val user = firebaseAuth.currentUser ?: return
        restoreFromFirestoreIfNeeded(user.uid)
        performInitialSync(user)
    }

    fun syncKitchenProfile(encodedProfile: String) {
        val userId = firebaseAuth.currentUser?.uid ?: return
        scope.launch { syncKitchenProfile(encodedProfile, userId) }
    }

    fun syncCookingSession(session: CookingSession) {
        val userId = firebaseAuth.currentUser?.uid ?: return
        scope.launch { syncCookingSession(session, userId) }
    }

    fun deleteCookingSession(id: String) {
        val userId = firebaseAuth.currentUser?.uid ?: return
        scope.launch {
            runCatching {
                userDocument(userId).collection(COOKING_SESSIONS).document(id).delete().awaitResult()
            }
        }
    }

    private suspend fun performInitialSync(user: FirebaseUser) {
        syncUserDetails(user)
        localKitchenProfile()?.let { syncKitchenProfile(it, user.uid) }
        CookingSessionStore(appContext).all().forEach { syncCookingSession(it, user.uid) }
    }

    private suspend fun syncUserDetails(user: FirebaseUser) {
        val reference = userDocument(user.uid)
        val existing = runCatching { reference.get().awaitResult() }.getOrNull()
        val values = mutableMapOf<String, Any?>(
            "email" to user.email,
            "displayName" to user.displayName,
            "lastSignInAt" to FieldValue.serverTimestamp(),
        )
        if (existing?.exists() == false) values["createdAt"] = FieldValue.serverTimestamp()
        runCatching { reference.set(values, SetOptions.merge()).awaitResult() }
    }

    private suspend fun syncKitchenProfile(encodedProfile: String, userId: String) {
        val data = runCatching { FirestoreProfileCodec.encode(JSONObject(encodedProfile)) }.getOrNull() ?: return
        runCatching {
            userDocument(userId).collection(PROFILE).document(KITCHEN_PROFILE)
                .set(data)
                .awaitResult()
        }
    }

    private suspend fun syncCookingSession(session: CookingSession, userId: String) {
        runCatching {
            userDocument(userId).collection(COOKING_SESSIONS).document(session.id)
                .set(FirestoreSessionCodec.encode(session))
                .awaitResult()
        }
    }

    private suspend fun restoreFromFirestoreIfNeeded(userId: String) {
        restoreKitchenProfileIfMissing(userId)
        restoreCookingSessionsIfMissing(userId)
    }

    private suspend fun restoreKitchenProfileIfMissing(userId: String) {
        val preferences = kitchenProfilePreferences()
        if (preferences.contains(AppConstants.Storage.KITCHEN_PROFILE_KEY)) return
        val document = runCatching {
            userDocument(userId).collection(PROFILE).document(KITCHEN_PROFILE).get().awaitResult()
        }.getOrNull() ?: return
        val data = document.data ?: return
        val encoded = runCatching { FirestoreProfileCodec.decode(data).toString() }.getOrNull() ?: return
        preferences.edit().putString(AppConstants.Storage.KITCHEN_PROFILE_KEY, encoded).commit()
    }

    private suspend fun restoreCookingSessionsIfMissing(userId: String) {
        val store = CookingSessionStore(appContext)
        if (store.all().isNotEmpty()) return
        val snapshot = runCatching {
            userDocument(userId).collection(COOKING_SESSIONS).get().awaitResult()
        }.getOrNull() ?: return
        snapshot.documents.forEach { document ->
            runCatching { FirestoreSessionCodec.decode(document.data.orEmpty(), document.id) }
                .getOrNull()
                ?.let(store::saveFromSync)
        }
    }

    private fun localKitchenProfile(): String? = kitchenProfilePreferences()
        .getString(AppConstants.Storage.KITCHEN_PROFILE_KEY, null)

    private fun kitchenProfilePreferences() = appContext.getSharedPreferences(
        AppConstants.Storage.KITCHEN_PROFILE_FILE,
        Context.MODE_PRIVATE,
    )

    private fun userDocument(userId: String) = firestore.collection(USERS).document(userId)

    companion object {
        private const val USERS = "users"
        private const val PROFILE = "profile"
        private const val KITCHEN_PROFILE = "kitchenProfile"
        private const val COOKING_SESSIONS = "cookingSessions"

        @Volatile private var instance: FirestoreSyncManager? = null

        fun getInstance(context: Context): FirestoreSyncManager = instance ?: synchronized(this) {
            instance ?: FirestoreSyncManager(context).also { instance = it }
        }
    }
}

internal object FirestoreProfileCodec {
    fun encode(profile: JSONObject): Map<String, Any?> = mapOf(
        "answers" to profile.optJSONObject("answers").toFirestoreValue(),
        "isComplete" to profile.optBoolean("isComplete"),
        "completedAt" to profile.nullableLong("completedAt")?.let(::Date),
    )

    fun decode(data: Map<String, Any?>): JSONObject = JSONObject()
        .put("answers", data["answers"].toJsonValue())
        .put("isComplete", data["isComplete"] as? Boolean ?: false)
        .apply { data["completedAt"].toEpochMillis()?.let { put("completedAt", it) } }
}

internal object FirestoreSessionCodec {
    fun encode(session: CookingSession): Map<String, Any?> = mapOf(
        "id" to session.id,
        "recipe" to JSONObject(RecipeJson.encode(session.recipe)).toFirestoreValue(),
        "currentStepIndex" to session.currentStepIndex,
        "completedStepIndices" to session.completedStepIndices.toList(),
        "servings" to session.servings,
        "timerEndDate" to session.timerEndMillis?.let(::Date),
        "timerRemainingSeconds" to session.timerRemainingSeconds,
        "isTimerRunning" to session.isTimerRunning,
        "isTimerComplete" to session.isTimerComplete,
        "timerTotalOverride" to session.timerTotalOverride,
        "activeTimerStepIndex" to session.activeTimerStepIndex,
        "startedAt" to Date(session.startedAtMillis),
        "updatedAt" to Date(session.updatedAtMillis),
        "status" to session.status.firestoreValue,
    )

    fun decode(data: Map<String, Any?>, documentId: String): CookingSession {
        val recipe = data["recipe"] as? Map<*, *>
            ?: throw IllegalArgumentException("Cooking session is missing its recipe.")
        return CookingSession(
            id = data["id"] as? String ?: documentId,
            recipe = RecipeJson.decode(recipe.toJsonObject().toString()),
            currentStepIndex = data.int("currentStepIndex"),
            completedStepIndices = (data["completedStepIndices"] as? List<*>)
                .orEmpty().mapNotNull { (it as? Number)?.toInt() }.toSet(),
            servings = data.int("servings").coerceAtLeast(1),
            timerEndMillis = (data["timerEndDate"] ?: data["timerEndMillis"]).toEpochMillis(),
            timerRemainingSeconds = data.int("timerRemainingSeconds"),
            isTimerRunning = data["isTimerRunning"] as? Boolean ?: false,
            isTimerComplete = data["isTimerComplete"] as? Boolean ?: false,
            timerTotalOverride = (data["timerTotalOverride"] as? Number)?.toInt(),
            activeTimerStepIndex = (data["activeTimerStepIndex"] as? Number)?.toInt(),
            startedAtMillis = (data["startedAt"] ?: data["startedAtMillis"]).toEpochMillis()
                ?: System.currentTimeMillis(),
            updatedAtMillis = (data["updatedAt"] ?: data["updatedAtMillis"]).toEpochMillis()
                ?: System.currentTimeMillis(),
            status = (data["status"] as? String).toCookingSessionStatus(),
        )
    }
}

private val CookingSessionStatus.firestoreValue: String
    get() = when (this) {
        CookingSessionStatus.NOT_STARTED -> "notStarted"
        CookingSessionStatus.ACTIVE -> "active"
        CookingSessionStatus.PAUSED -> "paused"
        CookingSessionStatus.COMPLETED -> "completed"
    }

private fun String?.toCookingSessionStatus(): CookingSessionStatus = when (this) {
    "active", "ACTIVE" -> CookingSessionStatus.ACTIVE
    "paused", "PAUSED" -> CookingSessionStatus.PAUSED
    "completed", "COMPLETED" -> CookingSessionStatus.COMPLETED
    else -> CookingSessionStatus.NOT_STARTED
}

private fun Map<String, Any?>.int(key: String): Int = (get(key) as? Number)?.toInt() ?: 0

private fun Any?.toEpochMillis(): Long? = when (this) {
    is Timestamp -> toDate().time
    is Date -> time
    is Number -> toLong()
    else -> null
}

private fun JSONObject?.toFirestoreValue(): Map<String, Any?> {
    if (this == null) return emptyMap()
    return buildMap {
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            put(key, this@toFirestoreValue.get(key).toFirestoreValue())
        }
    }
}

private fun Any?.toFirestoreValue(): Any? = when (this) {
    null, JSONObject.NULL -> null
    is JSONObject -> toFirestoreValue()
    is JSONArray -> List(length()) { get(it).toFirestoreValue() }
    else -> this
}

private fun Any?.toJsonValue(): Any = when (this) {
    null -> JSONObject.NULL
    is Map<*, *> -> toJsonObject()
    is List<*> -> JSONArray(map { it.toJsonValue() })
    is Timestamp -> toDate().time
    is Date -> time
    else -> this
}

private fun Map<*, *>.toJsonObject(): JSONObject = JSONObject().apply {
    this@toJsonObject.forEach { (key, value) ->
        if (key is String) put(key, value.toJsonValue())
    }
}

private fun JSONObject.nullableLong(key: String): Long? =
    if (!has(key) || isNull(key)) null else getLong(key)
