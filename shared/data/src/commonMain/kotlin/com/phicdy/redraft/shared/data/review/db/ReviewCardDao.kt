package com.phicdy.redraft.shared.data.review.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.phicdy.redraft.shared.data.history.db.HistoryEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewCardDao {
    /** Existing cards (same id) keep their schedule. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(cards: List<ReviewCardEntity>)

    @Query("SELECT MAX(source_created_at) FROM review_card")
    suspend fun newestSourceCreatedAt(): Long?

    /** Translation entries created after [since], oldest first, to make cards from. */
    @Query(
        """
        SELECT * FROM history_entry
        WHERE deleted_at IS NULL AND mode = :mode AND created_at > :since
        ORDER BY created_at, id
        LIMIT :limit
        """,
    )
    suspend fun getEntriesAfter(mode: String, since: Long, limit: Int): List<HistoryEntryEntity>

    /** Cards due at [now], most overdue first; cards of deleted entries are left out. */
    @Query(
        """
        SELECT c.* FROM review_card c JOIN history_entry e ON e.id = c.entry_id
        WHERE c.deleted_at IS NULL AND e.deleted_at IS NULL AND c.due_at <= :now
        ORDER BY c.due_at, c.id
        LIMIT :limit
        """,
    )
    suspend fun getDue(now: Long, limit: Int): List<ReviewCardEntity>

    @Query(
        """
        SELECT MIN(c.due_at) FROM review_card c JOIN history_entry e ON e.id = c.entry_id
        WHERE c.deleted_at IS NULL AND e.deleted_at IS NULL AND c.due_at > :now
        """,
    )
    suspend fun nextDueAfter(now: Long): Long?

    @Query(
        """
        SELECT COUNT(*) FROM review_card c JOIN history_entry e ON e.id = c.entry_id
        WHERE c.deleted_at IS NULL AND e.deleted_at IS NULL AND c.due_at <= :now
        """,
    )
    fun observeDueCount(now: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM review_card c JOIN history_entry e ON e.id = c.entry_id
        WHERE c.deleted_at IS NULL AND e.deleted_at IS NULL
        """,
    )
    suspend fun countActive(): Int

    @Query("SELECT * FROM review_card WHERE id = :id AND deleted_at IS NULL")
    suspend fun get(id: String): ReviewCardEntity?

    @Query(
        """
        UPDATE review_card
        SET due_at = :dueAt, interval_days = :intervalDays, ease_permille = :easePermille,
            repetitions = :repetitions, lapses = :lapses, last_reviewed_at = :reviewedAt, updated_at = :reviewedAt
        WHERE id = :id
        """,
    )
    suspend fun updateSchedule(
        id: String,
        dueAt: Long,
        intervalDays: Int,
        easePermille: Int,
        repetitions: Int,
        lapses: Int,
        reviewedAt: Long,
    )
}
