package com.phicdy.redraft.shared.ui.quick

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** What a `redraft://` link asks for. */
sealed interface QuickAccessCommand {
    /** `redraft://clipboard`: translate or proofread the clipboard text. */
    data object Clipboard : QuickAccessCommand

    /** `redraft://run?text=...`: translate or proofread [text]. */
    data class Run(val text: String) : QuickAccessCommand

    /** `redraft://open`: just bring the window to the front. */
    data object Open : QuickAccessCommand
}

const val QUICK_ACCESS_SCHEME: String = "redraft"

/** Parses a `redraft://` link; null for other schemes, unknown commands or an empty text. */
fun parseQuickAccessUri(uri: URI): QuickAccessCommand? {
    if (!uri.scheme.equals(QUICK_ACCESS_SCHEME, ignoreCase = true)) return null
    // redraft://clipboard has the command as host; redraft:clipboard as the scheme-specific part.
    val command = (uri.host ?: uri.schemeSpecificPart.substringBefore('?').trimStart('/')).lowercase()
    return when (command) {
        "clipboard" -> QuickAccessCommand.Clipboard
        "open" -> QuickAccessCommand.Open
        "run" -> queryParameter(uri.rawQuery, "text")?.takeIf { it.isNotBlank() }?.let(QuickAccessCommand::Run)
        else -> null
    }
}

private fun queryParameter(rawQuery: String?, name: String): String? = rawQuery
    ?.split('&')
    ?.map { it.split('=', limit = 2) }
    ?.firstOrNull { it.first() == name }
    ?.getOrNull(1)
    ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }

/** The clipboard's text, or null when it holds no text or cannot be read right now. */
fun readClipboardText(): String? = try {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
        clipboard.getData(DataFlavor.stringFlavor) as? String
    } else {
        null
    }
} catch (e: IllegalStateException) {
    // Another app holds the clipboard.
    null
} catch (e: UnsupportedFlavorException) {
    null
} catch (e: IOException) {
    null
}
