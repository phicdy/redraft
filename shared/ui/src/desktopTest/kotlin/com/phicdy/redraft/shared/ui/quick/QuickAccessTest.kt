package com.phicdy.redraft.shared.ui.quick

import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickAccessTest {
    @Test
    fun parsesCommands() {
        assertEquals(QuickAccessCommand.Clipboard, parseQuickAccessUri(URI("redraft://clipboard")))
        assertEquals(QuickAccessCommand.Clipboard, parseQuickAccessUri(URI("REDRAFT://Clipboard/")))
        assertEquals(QuickAccessCommand.Open, parseQuickAccessUri(URI("redraft://open")))
        assertEquals(QuickAccessCommand.Clipboard, parseQuickAccessUri(URI("redraft:clipboard")))
    }

    @Test
    fun runDecodesTheText() {
        val uri = URI("redraft://run?mode=x&text=%E4%BC%9A%E8%AD%B0%E3%82%92%E9%87%91%E6%9B%9C%E6%97%A5%E3%81%AB+move")

        assertEquals(QuickAccessCommand.Run("会議を金曜日に move"), parseQuickAccessUri(uri))
    }

    @Test
    fun rejectsOtherSchemesUnknownCommandsAndEmptyText() {
        assertNull(parseQuickAccessUri(URI("https://example.com/clipboard")))
        assertNull(parseQuickAccessUri(URI("redraft://delete-everything")))
        assertNull(parseQuickAccessUri(URI("redraft://run")))
        assertNull(parseQuickAccessUri(URI("redraft://run?text=+")))
    }
}
