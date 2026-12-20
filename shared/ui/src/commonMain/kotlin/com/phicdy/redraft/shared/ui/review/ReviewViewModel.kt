package com.phicdy.redraft.shared.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phicdy.redraft.shared.data.review.ReviewCard
import com.phicdy.redraft.shared.data.review.ReviewGrade
import com.phicdy.redraft.shared.data.review.ReviewRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant

data class ReviewUiState(
    val phase: ReviewPhase = ReviewPhase.Loading,
    /** Cards graded in this session. */
    val reviewedCount: Int = 0,
)

sealed interface ReviewPhase {
    data object Loading : ReviewPhase

    /** [remaining] includes [card]. */
    data class Reviewing(val card: ReviewCard, val isAnswerShown: Boolean, val remaining: Int) : ReviewPhase

    /** Nothing is due. [nextDueAt] is null when there are no cards later either. */
    data class Finished(val nextDueAt: Instant?, val totalCards: Int) : ReviewPhase

    data object Failed : ReviewPhase
}

/** One review session: due cards one by one, front first, then graded. */
class ReviewViewModel(
    private val repository: ReviewRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = mutableUiState.asStateFlow()

    private var queue: List<ReviewCard> = emptyList()
    private var loadJob: Job? = null

    /** Makes cards from new translations and starts a session with the cards due now. */
    fun start() {
        mutableUiState.value = ReviewUiState()
        load(importFirst = true)
    }

    fun onShowAnswer() {
        mutableUiState.update { state ->
            val phase = state.phase as? ReviewPhase.Reviewing ?: return@update state
            state.copy(phase = phase.copy(isAnswerShown = true))
        }
    }

    fun onGrade(grade: ReviewGrade) {
        val phase = uiState.value.phase as? ReviewPhase.Reviewing ?: return
        if (!phase.isAnswerShown || loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            // A card that is gone (its entry was deleted meanwhile) is simply skipped.
            val recorded = attempt {
                repository.record(phase.card.id, grade, clock.now())
                true
            }
            if (recorded == null) {
                mutableUiState.update { it.copy(phase = ReviewPhase.Failed) }
                return@launch
            }
            queue = queue.drop(1)
            mutableUiState.update { it.copy(reviewedCount = it.reviewedCount + 1) }
            if (queue.isEmpty()) {
                // Cards answered "again" come back once they are due; the next session picks them up.
                showNext(attempt { loadQueue() })
            } else {
                showNext(Unit)
            }
        }
    }

    private fun load(importFirst: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = attempt {
                if (importFirst) repository.importNewCards()
                loadQueue()
            }
            showNext(loaded)
        }
    }

    private suspend fun loadQueue() {
        queue = repository.dueCards(clock.now(), limit = SESSION_SIZE)
    }

    /** Shows the head of the queue, or the finished state; [loaded] is null when loading failed. */
    private suspend fun showNext(loaded: Unit?) {
        if (loaded == null) {
            mutableUiState.update { it.copy(phase = ReviewPhase.Failed) }
            return
        }
        val card = queue.firstOrNull()
        val phase = if (card != null) {
            ReviewPhase.Reviewing(card = card, isAnswerShown = false, remaining = queue.size)
        } else {
            attempt {
                ReviewPhase.Finished(nextDueAt = repository.nextDueAfter(clock.now()), totalCards = repository.countCards())
            } ?: ReviewPhase.Failed
        }
        mutableUiState.update { it.copy(phase = phase) }
    }

    private inline fun <T : Any> attempt(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val SESSION_SIZE: Int = 30
    }
}
