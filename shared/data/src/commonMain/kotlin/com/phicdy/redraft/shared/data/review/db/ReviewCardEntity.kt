package com.phicdy.redraft.shared.data.review.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.phicdy.redraft.shared.data.history.db.HistoryEntryEntity

/**
 * A flashcard made from an expression or grammar point of a translation, with its spaced
 * repetition schedule.
 *
 * [id] is derived from the source (`<entry id>/<kind>/<position>`), so importing the same entry
 * twice, or on two synced devices, yields the same card. Follows the sync-ready conventions of
 * `history_entry`: [deviceId], [createdAt]/[updatedAt] in epoch milliseconds and soft delete
 * through [deletedAt]. Cards of a deleted history entry are hidden by joining the entry.
 */
@Entity(
    tableName = "review_card",
    foreignKeys = [
        ForeignKey(
            entity = HistoryEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["due_at"]), Index(value = ["entry_id"])],
)
data class ReviewCardEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "entry_id")
    val entryId: String,
    @ColumnInfo(name = "device_id")
    val deviceId: String,
    /** `expression` or `grammar_point` (the `history_finding` kinds). */
    @ColumnInfo(name = "kind")
    val kind: String,
    /** The expression, or the grammar point's title. */
    @ColumnInfo(name = "front")
    val front: String,
    /** The meaning, or the grammar point's explanation. */
    @ColumnInfo(name = "back")
    val back: String,
    @ColumnInfo(name = "example")
    val example: String,
    /** `ErrorCategory` serial name, for grammar points. */
    @ColumnInfo(name = "category")
    val category: String?,
    /** `TranslationResult.ExpressionType` serial name, for expressions. */
    @ColumnInfo(name = "expression_type")
    val expressionType: String?,
    /** When the source entry was created; the next import starts after the newest one. */
    @ColumnInfo(name = "source_created_at")
    val sourceCreatedAt: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?,
    @ColumnInfo(name = "due_at")
    val dueAt: Long,
    @ColumnInfo(name = "interval_days")
    val intervalDays: Int,
    /** Ease factor × 1000 (2500 = 2.5), an integer so it compares exactly. */
    @ColumnInfo(name = "ease_permille")
    val easePermille: Int,
    @ColumnInfo(name = "repetitions")
    val repetitions: Int,
    @ColumnInfo(name = "lapses")
    val lapses: Int,
    @ColumnInfo(name = "last_reviewed_at")
    val lastReviewedAt: Long?,
)
