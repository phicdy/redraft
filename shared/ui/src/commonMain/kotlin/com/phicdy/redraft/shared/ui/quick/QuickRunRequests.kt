package com.phicdy.redraft.shared.ui.quick

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Text to translate or proofread that came from outside the main screen (menu bar, URL scheme). */
data class QuickRun(val id: Long, val text: String)

/**
 * Hands text from the desktop menu bar or the `redraft://` URL scheme to the main screen.
 *
 * The request stays pending until the main screen consumes it, so it is not lost when the app is
 * on another screen or still starting. A newer request replaces an unconsumed older one.
 */
class QuickRunRequests {
    private val mutablePending = MutableStateFlow<QuickRun?>(null)
    val pending: StateFlow<QuickRun?> = mutablePending.asStateFlow()
    private var nextId = 0L

    fun request(text: String) {
        if (text.isBlank()) return
        mutablePending.value = QuickRun(id = nextId++, text = text)
    }

    /** Clears [run] unless a newer request already replaced it. */
    fun consume(run: QuickRun) {
        mutablePending.update { current -> if (current?.id == run.id) null else current }
    }
}
