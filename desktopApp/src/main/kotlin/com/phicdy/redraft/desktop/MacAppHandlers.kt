package com.phicdy.redraft.desktop

import java.awt.Desktop
import java.awt.desktop.AppReopenedListener
import java.net.URI

/**
 * Hooks into macOS app events through java.awt.Desktop: `redraft://` links (registered in the
 * bundle's Info.plist) and a click on the Dock icon while the window is hidden. Does nothing where
 * these actions are unsupported, e.g. on Linux.
 */
internal fun installMacAppHandlers(onOpenUri: (URI) -> Unit, onReopen: () -> Unit) {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (desktop.isSupported(Desktop.Action.APP_OPEN_URI)) {
        desktop.setOpenURIHandler { event -> onOpenUri(event.uri) }
    }
    if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) {
        desktop.addAppEventListener(AppReopenedListener { onReopen() })
    }
}
