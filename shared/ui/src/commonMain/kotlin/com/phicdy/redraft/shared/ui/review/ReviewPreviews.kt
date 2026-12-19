package com.phicdy.redraft.shared.ui.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.phicdy.redraft.shared.data.review.ReviewCard
import com.phicdy.redraft.shared.data.review.ReviewSchedule
import com.phicdy.redraft.shared.model.ErrorCategory
import com.phicdy.redraft.shared.model.TranslationResult
import com.phicdy.redraft.shared.ui.theme.RedraftTheme
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

private val previewNow: Instant = Instant.parse("2026-12-19T00:00:00Z")

internal val sampleExpressionCard: ReviewCard = ReviewCard(
    id = "entry-1/expression/0",
    entryId = "entry-1",
    content = ReviewCard.Content.Expression(
        expression = "move the meeting",
        meaning = "会議の日時を変更する",
        type = TranslationResult.ExpressionType.Phrase,
        example = "Could we move the meeting to Friday?",
    ),
    schedule = ReviewSchedule.new(previewNow),
)

internal val sampleGrammarCard: ReviewCard = ReviewCard(
    id = "entry-1/grammar_point/0",
    entryId = "entry-1",
    content = ReviewCard.Content.GrammarPoint(
        title = "曜日の前置詞",
        explanation = "曜日や日付の前には on を使います。時刻は at、月や年は in です。",
        category = ErrorCategory.Preposition,
        example = "The meeting is on Friday at 3 p.m.",
    ),
    schedule = ReviewSchedule.new(previewNow),
)

@Composable
private fun ReviewContentPreview(uiState: ReviewUiState) {
    RedraftTheme {
        ReviewContent(
            uiState = uiState,
            timeZone = TimeZone.of("Asia/Tokyo"),
            onBack = {},
            onShowAnswer = {},
            onGrade = {},
            onRetry = {},
        )
    }
}

@Preview
@Composable
internal fun ReviewContentFrontPreview() {
    ReviewContentPreview(
        ReviewUiState(phase = ReviewPhase.Reviewing(sampleExpressionCard, isAnswerShown = false, remaining = 12)),
    )
}

@Preview
@Composable
internal fun ReviewContentAnswerPreview() {
    ReviewContentPreview(
        ReviewUiState(phase = ReviewPhase.Reviewing(sampleGrammarCard, isAnswerShown = true, remaining = 3)),
    )
}

@Preview
@Composable
internal fun ReviewContentFinishedPreview() {
    ReviewContentPreview(
        ReviewUiState(
            phase = ReviewPhase.Finished(nextDueAt = Instant.parse("2026-12-20T00:30:00Z"), totalCards = 42),
            reviewedCount = 12,
        ),
    )
}

@Preview
@Composable
internal fun ReviewContentEmptyPreview() {
    ReviewContentPreview(ReviewUiState(phase = ReviewPhase.Finished(nextDueAt = null, totalCards = 0)))
}
