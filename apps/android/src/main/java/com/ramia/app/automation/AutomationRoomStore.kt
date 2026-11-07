package com.ramia.app.automation

import android.content.Context
import androidx.room.Room
import com.ramia.core.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class AutomationRoomStore private constructor(private val dao: AutomationDao) {
    fun observe(userId: String): Flow<List<Automation>> = dao.observeForUser(userId).map { rows -> rows.map(AutomationRow::toDomain) }
    fun observeRuns(automationId: String): Flow<List<AutomationRun>> = dao.observeRuns(automationId).map { rows -> rows.map(AutomationRunRow::toDomain) }
    suspend fun find(id: String): Automation? = dao.find(id)?.toDomain()
    suspend fun activeForUser(userId: String): List<Automation> = dao.activeForUser(userId).map(AutomationRow::toDomain)
    suspend fun save(value: Automation) {
        AutomationValidator.validate(value)?.let { throw IllegalArgumentException(it) }
        dao.put(value.toRow())
    }
    suspend fun pauseAll() { dao.setAllActiveStatus(AutomationStatus.PAUSED.name) }
    suspend fun due(now: Long, limit: Int = 20): List<Automation> = dao.due(now, limit.coerceIn(1, 100)).map(AutomationRow::toDomain)
    suspend fun setStatus(id: String, status: AutomationStatus) = dao.setStatus(id, status.name)
    suspend fun updateSchedule(id: String, nextRun: Long?, syncState: String = "SYNCED") = dao.updateSchedule(id, nextRun, syncState)
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun startRun(run: AutomationRun): Boolean = dao.tryStartRun(run.toRow())
    suspend fun finishRun(run: AutomationRun) {
        require(run.endedAt != null) { "Une exécution terminée doit avoir une date de fin." }
        dao.finishRun(run.id, run.endedAt, run.status.name, run.steps.toJson(), run.error, run.resultSummary)
        dao.releaseAutomation(run.automationId, run.endedAt, run.resultSummary ?: run.error)
    }
    suspend fun recoverInterruptedRuns(now: Long, timeoutMillis: Long = 30 * 60 * 1000L) {
        dao.failInterruptedRuns(now - timeoutMillis, now)
        dao.releaseOrphanedAutomationLocks()
    }

    companion object {
        @Volatile private var instance: AutomationRoomStore? = null
        fun get(context: Context): AutomationRoomStore = instance ?: synchronized(this) {
            instance ?: AutomationRoomStore(Room.databaseBuilder(context.applicationContext, AutomationDatabase::class.java, "ramia-automations.db").build().automationDao()).also { instance = it }
        }
    }
}

private fun Automation.toRow() = AutomationRow(
    id, userId, name, status.name, trigger.toJson().toString(), conditions.toJson().toString(), actions.toJson().toString(),
    requiresConfirmation, failurePolicy.name, createdAt, lastRun, nextRun, lastResult, runCount,
)
private fun AutomationRow.toDomain() = Automation(
    id, userId, name, AutomationStatus.valueOf(status), JSONObject(triggerJson).toTrigger(), JSONArray(conditionsJson).toConditions(),
    JSONArray(actionsJson).toActions(), requiresConfirmation, FailurePolicy.valueOf(failurePolicy), createdAt, lastRun, nextRun, lastResult, runCount,
)
private fun AutomationRun.toRow() = AutomationRunRow(id, automationId, startedAt, endedAt, status.name, steps.toJson().toString(), error, resultSummary)
private fun AutomationRunRow.toDomain() = AutomationRun(id, automationId, startedAt, endedAt, AutomationRunStatus.valueOf(status), JSONArray(stepsJson).toSteps(), error, resultSummary)

private fun AutomationTrigger.toJson() = JSONObject().apply {
    put("type", type.name); putNullable("event", event); putNullable("frequency", frequency?.name); putNullable("atEpochMillis", atEpochMillis)
    putNullable("hour", hour); putNullable("minute", minute); putNullable("dayOfWeek", dayOfWeek); putNullable("dayOfMonth", dayOfMonth)
    putNullable("delayMinutes", delayMinutes); putNullable("timeZone", timeZone)
}
private fun JSONObject.toTrigger() = AutomationTrigger(
    TriggerType.valueOf(getString("type")), optString("event").takeIf(String::isNotEmpty),
    optString("frequency").takeIf(String::isNotEmpty)?.let(ScheduleFrequency::valueOf), optLong("atEpochMillis").takeIf { has("atEpochMillis") && !isNull("atEpochMillis") },
    optInt("hour").takeIf { has("hour") }, optInt("minute").takeIf { has("minute") }, optInt("dayOfWeek").takeIf { has("dayOfWeek") },
    optInt("dayOfMonth").takeIf { has("dayOfMonth") }, optInt("delayMinutes").takeIf { has("delayMinutes") }, optString("timeZone").takeIf(String::isNotEmpty),
)
private fun List<AutomationCondition>.toJson() = JSONArray().also { array -> forEach { c -> array.put(JSONObject().put("type", c.type).put("arguments", c.arguments.toJson())) } }
private fun JSONArray.toConditions() = (0 until length()).map { getJSONObject(it).let { o -> AutomationCondition(o.getString("type"), o.getJSONObject("arguments").toStringMap()) } }
private fun List<AutomationAction>.toJson() = JSONArray().also { array -> forEach { a -> array.put(JSONObject().put("tool", a.tool).put("arguments", a.arguments.toJson()).put("requiresConfirmation", a.requiresConfirmation)) } }
private fun JSONArray.toActions() = (0 until length()).map { getJSONObject(it).let { o -> AutomationAction(o.getString("tool"), o.getJSONObject("arguments").toStringMap(), o.optBoolean("requiresConfirmation")) } }
private fun List<AutomationStepLog>.toJson() = JSONArray().also { array -> forEach { s -> array.put(JSONObject().put("index", s.index).put("tool", s.tool).put("status", s.status).putNullable("message", s.message)) } }
private fun JSONArray.toSteps() = (0 until length()).map { getJSONObject(it).let { o -> AutomationStepLog(o.getInt("index"), o.getString("tool"), o.getString("status"), o.optString("message").takeIf(String::isNotEmpty)) } }
private fun Map<String, String>.toJson() = JSONObject().also { o -> forEach { (key, value) -> o.put(key, value) } }
private fun JSONObject.toStringMap() = keys().asSequence().associateWith { getString(it) }
private fun JSONObject.putNullable(key: String, value: Any?) { if (value == null) put(key, JSONObject.NULL) else put(key, value) }
