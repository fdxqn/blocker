package com.merxury.blocker.core.ai.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.merxury.blocker.core.ai.model.AdviceLevel
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.ComponentAdvice
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "component_advice_cache",
    primaryKeys = ["packageName", "componentName"],
)
data class ComponentAdviceEntity(
    val packageName: String,
    val componentName: String,
    val purposeShort: String,
    val disableImpactShort: String,
    val level: String,
    val source: String,
    val updatedAt: Long,
) {
    fun toDomain(): ComponentAdvice = ComponentAdvice(
        packageName = packageName,
        componentName = componentName,
        purposeShort = purposeShort,
        disableImpactShort = disableImpactShort,
        level = runCatching { AdviceLevel.valueOf(level) }.getOrDefault(AdviceLevel.OPTIONAL),
        source = runCatching { AdviceSource.valueOf(source) }.getOrDefault(AdviceSource.AI_GENERATED),
        updatedAt = updatedAt,
    )

    companion object {
        fun fromDomain(model: ComponentAdvice): ComponentAdviceEntity = ComponentAdviceEntity(
            packageName = model.packageName,
            componentName = model.componentName,
            purposeShort = model.purposeShort,
            disableImpactShort = model.disableImpactShort,
            level = model.level.name,
            source = model.source.name,
            updatedAt = model.updatedAt,
        )
    }
}

/**
 * 脱敏运行行为记录：仅保存包名、组件类名、事件类型和时间戳，绝不记录屏幕文本。
 */
@Entity(tableName = "runtime_event_log")
data class RuntimeEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val className: String,
    val eventType: String, // WINDOW_OPEN / AD_SUSPECT / BACKGROUND_WAKE / CRASH_SUSPECT
    val timestamp: Long,
)

/**
 * 防崩保险丝记录：追踪最近被禁用的组件，便于崩溃时一键恢复。
 */
@Entity(tableName = "crash_guard_record")
data class CrashGuardRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val componentName: String,
    val disabledAt: Long,
    val restored: Boolean = false,
)

@Dao
interface ComponentAdviceDao {
    @Query("SELECT * FROM component_advice_cache WHERE packageName = :packageName")
    fun observeByPackage(packageName: String): Flow<List<ComponentAdviceEntity>>

    @Query("SELECT * FROM component_advice_cache WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): List<ComponentAdviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ComponentAdviceEntity>)

    @Query("DELETE FROM component_advice_cache WHERE packageName = :packageName")
    suspend fun clearPackage(packageName: String)
}

@Dao
interface RuntimeEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: RuntimeEventEntity)

    @Query("SELECT * FROM runtime_event_log WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun getEventsSince(sinceMillis: Long): List<RuntimeEventEntity>

    @Query("DELETE FROM runtime_event_log WHERE timestamp < :beforeMillis")
    suspend fun pruneBefore(beforeMillis: Long)
}

@Dao
interface CrashGuardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CrashGuardRecordEntity)

    @Query(
        "SELECT * FROM crash_guard_record " +
            "WHERE packageName = :packageName AND restored = 0 AND disabledAt >= :sinceMillis " +
            "ORDER BY disabledAt DESC",
    )
    suspend fun getRecentActiveDisables(packageName: String, sinceMillis: Long): List<CrashGuardRecordEntity>

    @Query("UPDATE crash_guard_record SET restored = 1 WHERE packageName = :packageName AND componentName = :componentName")
    suspend fun markRestored(packageName: String, componentName: String)
}

@Database(
    entities = [
        ComponentAdviceEntity::class,
        RuntimeEventEntity::class,
        CrashGuardRecordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AiAssistantDatabase : RoomDatabase() {
    abstract fun componentAdviceDao(): ComponentAdviceDao
    abstract fun runtimeEventDao(): RuntimeEventDao
    abstract fun crashGuardDao(): CrashGuardDao
}
