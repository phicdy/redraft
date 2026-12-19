package com.phicdy.redraft.shared.data.review

import com.phicdy.redraft.shared.data.history.DeviceIdProvider
import com.phicdy.redraft.shared.data.history.HistoryMapper
import com.phicdy.redraft.shared.data.history.HistoryResult
import com.phicdy.redraft.shared.data.history.db.FindingKind
import com.phicdy.redraft.shared.data.history.db.HistoryEntryEntity
import com.phicdy.redraft.shared.data.review.db.ReviewCardDao
import com.phicdy.redraft.shared.data.review.db.ReviewCardEntity
import com.phicdy.redraft.shared.model.InputMode
import com.phicdy.redraft.shared.model.TranslationResult
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.Instant

class RoomReviewRepository(
    private val dao: ReviewCardDao,
    private val deviceIdProvider: DeviceIdProvider,
    private val clock: Clock = Clock.System,
) : ReviewRepository {
    override suspend fun importNewCards() {
        var since = dao.newestSourceCreatedAt() ?: Long.MIN_VALUE
        val mode = HistoryMapper.modeValue(InputMode.Translate)
        while (true) {
            val entries = dao.getEntriesAfter(mode = mode, since = since, limit = IMPORT_BATCH)
            if (entries.isEmpty()) return
            val deviceId = deviceIdProvider.deviceId()
            val now = clock.now().toEpochMilliseconds()
            dao.insertIfAbsent(entries.flatMap { cardsFor(it, deviceId, now) })
            since = entries.last().createdAt
            if (entries.size < IMPORT_BATCH) return
        }
    }

    override suspend fun dueCards(now: Instant, limit: Int): List<ReviewCard> =
        dao.getDue(now.toEpochMilliseconds(), limit).mapNotNull(::toCard)

    override suspend fun nextDueAfter(now: Instant): Instant? =
        dao.nextDueAfter(now.toEpochMilliseconds())?.let(Instant::fromEpochMilliseconds)

    override fun observeDueCount(now: Instant): Flow<Int> = dao.observeDueCount(now.toEpochMilliseconds())

    override suspend fun countCards(): Int = dao.countActive()

    override suspend fun record(cardId: String, grade: ReviewGrade, now: Instant): ReviewSchedule? {
        val card = dao.get(cardId) ?: return null
        val next = card.schedule().next(grade, now)
        dao.updateSchedule(
            id = cardId,
            dueAt = next.dueAt.toEpochMilliseconds(),
            intervalDays = next.intervalDays,
            easePermille = next.easePermille,
            repetitions = next.repetitions,
            lapses = next.lapses,
            reviewedAt = now.toEpochMilliseconds(),
        )
        return next
    }

    private fun cardsFor(entity: HistoryEntryEntity, deviceId: String, now: Long): List<ReviewCardEntity> {
        val result = (HistoryMapper.toEntry(entity)?.result as? HistoryResult.Translation)?.result ?: return emptyList()
        fun card(
            kind: String,
            position: Int,
            front: String,
            back: String,
            example: String,
            category: String?,
            expressionType: String?,
        ): ReviewCardEntity = ReviewCardEntity(
            id = "${entity.id}/$kind/$position",
            entryId = entity.id,
            deviceId = deviceId,
            kind = kind,
            front = front,
            back = back,
            example = example,
            category = category,
            expressionType = expressionType,
            sourceCreatedAt = entity.createdAt,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            dueAt = now,
            intervalDays = 0,
            easePermille = ReviewSchedule.INITIAL_EASE,
            repetitions = 0,
            lapses = 0,
            lastReviewedAt = null,
        )
        val expressions = result.expressions.mapIndexed { index, expression: TranslationResult.Expression ->
            card(
                kind = FindingKind.EXPRESSION,
                position = index,
                front = expression.expression,
                back = expression.meaning,
                example = expression.example,
                category = null,
                expressionType = HistoryMapper.expressionTypeValue(expression.type),
            )
        }
        val grammarPoints = result.grammarPoints.mapIndexed { index, point ->
            card(
                kind = FindingKind.GRAMMAR_POINT,
                position = index,
                front = point.title,
                back = point.explanation,
                example = point.example,
                category = HistoryMapper.categoryValue(point.category),
                expressionType = null,
            )
        }
        return expressions + grammarPoints
    }

    /** Null for a card this version cannot show, e.g. a kind or category written by a newer version. */
    private fun toCard(entity: ReviewCardEntity): ReviewCard? {
        val content = when (entity.kind) {
            FindingKind.EXPRESSION -> entity.expressionType?.let(HistoryMapper::expressionTypeFor)?.let { type ->
                ReviewCard.Content.Expression(entity.front, entity.back, type, entity.example)
            }
            FindingKind.GRAMMAR_POINT -> entity.category?.let(HistoryMapper::categoryFor)?.let { category ->
                ReviewCard.Content.GrammarPoint(entity.front, entity.back, category, entity.example)
            }
            else -> null
        } ?: return null
        return ReviewCard(id = entity.id, entryId = entity.entryId, content = content, schedule = entity.schedule())
    }

    private fun ReviewCardEntity.schedule(): ReviewSchedule = ReviewSchedule(
        dueAt = Instant.fromEpochMilliseconds(dueAt),
        intervalDays = intervalDays,
        easePermille = easePermille,
        repetitions = repetitions,
        lapses = lapses,
    )

    private companion object {
        const val IMPORT_BATCH: Int = 200
    }
}
