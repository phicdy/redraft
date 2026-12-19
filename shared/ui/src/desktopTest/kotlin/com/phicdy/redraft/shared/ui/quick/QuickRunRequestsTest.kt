package com.phicdy.redraft.shared.ui.quick

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickRunRequestsTest {
    @Test
    fun requestStaysPendingUntilConsumed() {
        val requests = QuickRunRequests()

        requests.request("Hello")
        val run = requests.pending.value!!
        assertEquals("Hello", run.text)

        requests.consume(run)
        assertNull(requests.pending.value)
    }

    @Test
    fun consumingAnOlderRequestKeepsTheNewerOne() {
        val requests = QuickRunRequests()
        requests.request("first")
        val first = requests.pending.value!!
        requests.request("second")

        requests.consume(first)

        assertEquals("second", requests.pending.value?.text)
    }

    @Test
    fun blankTextIsIgnored() {
        val requests = QuickRunRequests()

        requests.request("  \n")

        assertNull(requests.pending.value)
    }
}
