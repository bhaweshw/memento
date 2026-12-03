package app.capsule.focus.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity
data class PlanSettings(
    @PrimaryKey val id: Int = 1,
    val setupComplete: Boolean = false,
    val manualMinutes: Int = 120,
    val startMinute: Int = 9 * 60,
    val endMinute: Int = 18 * 60,
    val restMask: Int = 96,
)

@Entity
data class Goal(@PrimaryKey val id: String, val title: String, val dueDate: String?)

@Entity
data class Target(
    @PrimaryKey val id: String,
    val title: String,
    val goalId: String?,
    val plannedMinutes: Int,
    val highStakes: Boolean,
    val dueDate: String?,
    val createdAt: Long,
    val done: Boolean = false,
)

@Entity
data class DayPlan(
    @PrimaryKey val date: String,
    val minimumMs: Long,
    val scaleMs: Long,
    val referenceDate: String?,
    val rest: Boolean,
)

@Entity
data class ActiveFocus(
    @PrimaryKey val id: Int = 1,
    val sessionId: String,
    val targetId: String?,
    val plannedMs: Long?,
    val bankedMs: Long,
    val startedElapsedMs: Long?,
    val startedWallMs: Long?,
    val bootCount: Int,
    val zoneId: String,
)

@Entity
data class FocusSegment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val startWallMs: Long,
    val durationMs: Long,
    val zoneId: String,
)

@Entity
data class FocusSession(
    @PrimaryKey val id: String,
    val targetId: String?,
    val endedAt: Long,
    val durationMs: Long,
    val outcome: String,
)

@Entity(primaryKeys = ["sessionId", "date"])
data class WorkCredit(val sessionId: String, val date: String, val durationMs: Long, val meaningful: Boolean)

data class CreditTotal(val date: String, val workedMs: Long, val meaningful: Boolean)

@Dao
interface CapsuleDao {
    @Query("SELECT * FROM PlanSettings WHERE id = 1")
    suspend fun settings(): PlanSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSettings(settings: PlanSettings)

    @Query("SELECT * FROM DayPlan WHERE date <= :date ORDER BY date")
    suspend fun plansThrough(date: String): List<DayPlan>

    @Query("SELECT * FROM DayPlan WHERE date = :date")
    suspend fun planFor(date: String): DayPlan?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlan(day: DayPlan)

    @Query("SELECT date, SUM(durationMs) AS workedMs, MAX(meaningful) AS meaningful FROM WorkCredit GROUP BY date")
    suspend fun workByDay(): List<CreditTotal>

    @Query("SELECT * FROM FocusSession ORDER BY endedAt DESC LIMIT 12")
    suspend fun recentSessions(): List<FocusSession>

    @Query("SELECT * FROM ActiveFocus WHERE id = 1")
    suspend fun active(): ActiveFocus?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putActive(focus: ActiveFocus)

    @Query("DELETE FROM ActiveFocus WHERE id = 1")
    suspend fun clearActive()

    @Insert
    suspend fun addSegment(segment: FocusSegment)

    @Query("SELECT * FROM FocusSegment WHERE sessionId = :id ORDER BY id")
    suspend fun segments(id: String): List<FocusSegment>

    @Query("DELETE FROM FocusSegment WHERE sessionId = :id")
    suspend fun clearSegments(id: String)

    @Insert
    suspend fun addSession(session: FocusSession)

    @Insert
    suspend fun addCredits(credits: List<WorkCredit>)

    @Query("SELECT * FROM Goal ORDER BY dueDate IS NULL, dueDate, title")
    suspend fun goals(): List<Goal>

    @Insert
    suspend fun addGoal(goal: Goal)

    @Query("SELECT * FROM Target ORDER BY done, highStakes DESC, dueDate IS NULL, dueDate, createdAt")
    suspend fun targets(): List<Target>

    @Query("SELECT * FROM Target WHERE id = :id")
    suspend fun target(id: String): Target?

    @Insert
    suspend fun addTarget(target: Target)

    @Query("UPDATE Target SET done = :done WHERE id = :id")
    suspend fun markTarget(id: String, done: Boolean)
}

@Database(
    entities = [
        PlanSettings::class, Goal::class, Target::class, DayPlan::class, ActiveFocus::class,
        FocusSegment::class, FocusSession::class, WorkCredit::class,
    ],
    version = 1,
)
abstract class CapsuleDatabase : RoomDatabase() {
    abstract fun capsule(): CapsuleDao

    companion object {
        @Volatile private var instance: CapsuleDatabase? = null

        fun get(context: Context): CapsuleDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                CapsuleDatabase::class.java,
                "capsule.db",
            ).build().also { instance = it }
        }
    }
}
