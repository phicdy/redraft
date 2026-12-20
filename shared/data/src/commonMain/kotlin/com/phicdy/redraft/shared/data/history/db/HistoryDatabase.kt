package com.phicdy.redraft.shared.data.history.db

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.phicdy.redraft.shared.data.report.db.WeeklyReportDao
import com.phicdy.redraft.shared.data.report.db.WeeklyReportEntity
import com.phicdy.redraft.shared.data.review.db.ReviewCardDao
import com.phicdy.redraft.shared.data.review.db.ReviewCardEntity
import kotlin.coroutines.CoroutineContext

/**
 * Local history of translations and proofreading, and the weekly reports made from it. The schema
 * of each version is exported to `shared/data/schemas`; changing an entity requires a new version
 * and a migration.
 *
 * Versions: 1 history tables; 2 adds `weekly_report`; 3 adds `review_card`. Both are new tables,
 * so automatic migrations.
 */
@Database(
    entities = [
        HistoryEntryEntity::class,
        HistoryFindingEntity::class,
        WeeklyReportEntity::class,
        ReviewCardEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
@ConstructedBy(HistoryDatabaseConstructor::class)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    abstract fun weeklyReportDao(): WeeklyReportDao

    abstract fun reviewCardDao(): ReviewCardDao
}

// The Room compiler generates the `actual` implementations for each target.
@Suppress("KotlinNoActualForExpect")
expect object HistoryDatabaseConstructor : RoomDatabaseConstructor<HistoryDatabase> {
    override fun initialize(): HistoryDatabase
}

/** File name of the history database. */
internal const val HISTORY_DATABASE_FILE_NAME: String = "history.db"

/**
 * Finishes a platform builder. The bundled SQLite driver gives every platform the same SQLite
 * version and features, instead of whatever the OS ships.
 */
internal fun RoomDatabase.Builder<HistoryDatabase>.buildHistoryDatabase(
    queryContext: CoroutineContext,
): HistoryDatabase = setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(queryContext)
    .build()
