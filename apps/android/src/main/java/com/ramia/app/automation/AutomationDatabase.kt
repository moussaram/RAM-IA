package com.ramia.app.automation

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "automations", indices = [Index("userId"), Index("status", "nextRun")])
data class AutomationRow(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val status: String,
    val triggerJson: String,
    val conditionsJson: String,
    val actionsJson: String,
    val requiresConfirmation: Boolean,
    val failurePolicy: String,
    val createdAt: Long,
    val lastRun: Long?,
    val nextRun: Long?,
    val lastResult: String?,
    val runCount: Int,
    val syncState: String = "PENDING",
    val isRunning: Boolean = false,
)

@Entity(tableName = "automation_runs", indices = [Index("automationId", "startedAt")])
data class AutomationRunRow(
    @PrimaryKey val id: String,
    val automationId: String,
    val startedAt: Long,
    val endedAt: Long?,
    val status: String,
    val stepsJson: String,
    val error: String?,
    val resultSummary: String?,
)

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automations WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeForUser(userId: String): Flow<List<AutomationRow>>

    @Query("SELECT * FROM automations WHERE id = :id LIMIT 1")
    suspend fun find(id: String): AutomationRow?

    @Query("SELECT * FROM automations WHERE userId = :userId AND status = 'ACTIVE'")
    suspend fun activeForUser(userId: String): List<AutomationRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: AutomationRow)

    @Query("UPDATE automations SET status = :status, syncState = 'PENDING' WHERE id = :id")
    suspend fun setStatus(id: String, status: String)

    @Query("UPDATE automations SET status = :status, syncState = 'PENDING' WHERE status = 'ACTIVE'")
    suspend fun setAllActiveStatus(status: String)

    @Query("UPDATE automations SET nextRun = :nextRun, syncState = :syncState WHERE id = :id")
    suspend fun updateSchedule(id: String, nextRun: Long?, syncState: String = "SYNCED")

    @Query("DELETE FROM automations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM automations WHERE status = 'ACTIVE' AND nextRun <= :now ORDER BY nextRun LIMIT :limit")
    suspend fun due(now: Long, limit: Int): List<AutomationRow>

    @Query("SELECT * FROM automation_runs WHERE automationId = :automationId ORDER BY startedAt DESC LIMIT :limit")
    fun observeRuns(automationId: String, limit: Int = 50): Flow<List<AutomationRunRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRun(run: AutomationRunRow)

    @Query("UPDATE automation_runs SET endedAt = :endedAt, status = :status, stepsJson = :stepsJson, error = :error, resultSummary = :summary WHERE id = :id")
    suspend fun finishRun(id: String, endedAt: Long, status: String, stepsJson: String, error: String?, summary: String?)

    @Query("UPDATE automations SET isRunning = 1 WHERE id = :automationId AND status = 'ACTIVE' AND isRunning = 0")
    suspend fun reserveAutomation(automationId: String): Int

    @Query("UPDATE automations SET isRunning = 0, lastRun = :endedAt, lastResult = :summary, runCount = runCount + 1 WHERE id = :automationId")
    suspend fun releaseAutomation(automationId: String, endedAt: Long, summary: String?)

    @Query("UPDATE automation_runs SET endedAt = :now, status = 'FAILED', error = 'Interrupted by process restart' WHERE status = 'RUNNING' AND startedAt < :staleBefore")
    suspend fun failInterruptedRuns(staleBefore: Long, now: Long)

    @Query("UPDATE automations SET isRunning = 0 WHERE isRunning = 1 AND id NOT IN (SELECT automationId FROM automation_runs WHERE status = 'RUNNING')")
    suspend fun releaseOrphanedAutomationLocks()

    @Transaction
    suspend fun tryStartRun(run: AutomationRunRow): Boolean {
        if (reserveAutomation(run.automationId) != 1) return false
        return try {
            insertRun(run)
            true
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            releaseAutomation(run.automationId, run.startedAt, "run-conflict")
            false
        }
    }
}

@Database(entities = [AutomationRow::class, AutomationRunRow::class], version = 1, exportSchema = true)
abstract class AutomationDatabase : RoomDatabase() {
    abstract fun automationDao(): AutomationDao
}
