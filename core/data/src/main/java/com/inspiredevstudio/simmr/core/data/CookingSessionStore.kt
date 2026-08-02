package com.inspiredevstudio.simmr.core.data

import android.content.Context
import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.core.model.CookingSessionStatus
import org.json.JSONArray
import org.json.JSONObject

class CookingSessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        "simmr_cooking_sessions",
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun all(): List<CookingSession> = load().sortedByDescending { it.updatedAtMillis }

    fun active(): CookingSession? = all().firstOrNull { it.status == CookingSessionStatus.ACTIVE }

    @Synchronized
    fun save(session: CookingSession) {
        save(session, shouldSync = true)
    }

    @Synchronized
    internal fun saveFromSync(session: CookingSession) {
        save(session, shouldSync = false)
    }

    private fun save(session: CookingSession, shouldSync: Boolean) {
        val sessions = load().toMutableList()
        val index = sessions.indexOfFirst { it.id == session.id }
        if (index >= 0) sessions[index] = session else sessions += session
        val live = sessions.filter {
            it.status == CookingSessionStatus.ACTIVE || it.status == CookingSessionStatus.PAUSED
        }
        val inactive = listOf(CookingSessionStatus.COMPLETED, CookingSessionStatus.NOT_STARTED)
            .flatMap { status ->
                sessions.filter { it.status == status }
                    .sortedByDescending { it.updatedAtMillis }
                    .take(MAX_INACTIVE_PER_STATUS)
        }
        write(live + inactive)
        if (shouldSync) FirestoreSyncManager.getInstance(appContext).syncCookingSession(session)
    }

    @Synchronized
    fun delete(id: String) {
        write(load().filterNot { it.id == id })
        FirestoreSyncManager.getInstance(appContext).deleteCookingSession(id)
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY).commit()
    }

    private fun load(): List<CookingSession> {
        val raw = preferences.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                runCatching { decode(array.getJSONObject(index)) }.getOrNull()
            }.filterNotNull()
        }.getOrDefault(emptyList())
    }

    private fun write(sessions: List<CookingSession>) {
        val array = JSONArray()
        sessions.forEach { array.put(encode(it)) }
        preferences.edit().putString(KEY, array.toString()).apply()
    }

    private fun encode(session: CookingSession): JSONObject = JSONObject()
        .put("id", session.id)
        .put("recipe", JSONObject(RecipeJson.encode(session.recipe)))
        .put("currentStepIndex", session.currentStepIndex)
        .put("completedStepIndices", JSONArray(session.completedStepIndices.toList()))
        .put("servings", session.servings)
        .put("timerEndMillis", session.timerEndMillis ?: JSONObject.NULL)
        .put("timerRemainingSeconds", session.timerRemainingSeconds)
        .put("isTimerRunning", session.isTimerRunning)
        .put("isTimerComplete", session.isTimerComplete)
        .put("timerTotalOverride", session.timerTotalOverride ?: JSONObject.NULL)
        .put("activeTimerStepIndex", session.activeTimerStepIndex ?: JSONObject.NULL)
        .put("startedAtMillis", session.startedAtMillis)
        .put("updatedAtMillis", session.updatedAtMillis)
        .put("status", session.status.name)

    private fun decode(json: JSONObject): CookingSession = CookingSession(
        id = json.getString("id"),
        recipe = RecipeJson.decode(json.getJSONObject("recipe").toString()),
        currentStepIndex = json.optInt("currentStepIndex"),
        completedStepIndices = json.optJSONArray("completedStepIndices")?.let { array ->
            List(array.length()) { array.getInt(it) }.toSet()
        }.orEmpty(),
        servings = json.getInt("servings"),
        timerEndMillis = json.nullableLong("timerEndMillis"),
        timerRemainingSeconds = json.optInt("timerRemainingSeconds"),
        isTimerRunning = json.optBoolean("isTimerRunning"),
        isTimerComplete = json.optBoolean("isTimerComplete"),
        timerTotalOverride = json.nullableInt("timerTotalOverride"),
        activeTimerStepIndex = json.nullableInt("activeTimerStepIndex"),
        startedAtMillis = json.getLong("startedAtMillis"),
        updatedAtMillis = json.getLong("updatedAtMillis"),
        status = runCatching {
            CookingSessionStatus.valueOf(json.getString("status"))
        }.getOrDefault(CookingSessionStatus.NOT_STARTED),
    )

    private fun JSONObject.nullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else getInt(key)

    private fun JSONObject.nullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else getLong(key)

    private companion object {
        const val KEY = "sessions"
        const val MAX_INACTIVE_PER_STATUS = 50
    }
}
