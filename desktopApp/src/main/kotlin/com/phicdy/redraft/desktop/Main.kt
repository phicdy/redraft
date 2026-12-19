package com.phicdy.redraft.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import com.phicdy.redraft.shared.ui.RedraftApp
import com.phicdy.redraft.shared.ui.di.redraftModules
import com.phicdy.redraft.shared.ui.quick.QuickAccessCommand
import com.phicdy.redraft.shared.ui.quick.QuickRunRequests
import com.phicdy.redraft.shared.ui.quick.RedraftTrayIcon
import com.phicdy.redraft.shared.ui.quick.parseQuickAccessUri
import com.phicdy.redraft.shared.ui.quick.readClipboardText
import kotlinx.coroutines.flow.MutableSharedFlow
import org.koin.core.context.startKoin

fun main() {
    val koin = startKoin {
        modules(redraftModules)
    }.koin
    val quickRuns = koin.get<QuickRunRequests>()
    // Requests to show the window, from the menu bar, a redraft:// link or the Dock (AWT threads).
    val showRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun handle(command: QuickAccessCommand) {
        when (command) {
            QuickAccessCommand.Clipboard -> readClipboardText()?.let(quickRuns::request)
            is QuickAccessCommand.Run -> quickRuns.request(command.text)
            QuickAccessCommand.Open -> Unit
        }
        showRequests.tryEmit(Unit)
    }

    // Installed before the window exists, so a link that launches the app is not missed.
    installMacAppHandlers(
        onOpenUri = { uri -> parseQuickAccessUri(uri)?.let(::handle) },
        onReopen = { showRequests.tryEmit(Unit) },
    )

    application {
        var isVisible by remember { mutableStateOf(true) }
        var frontRequests by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            showRequests.collect {
                isVisible = true
                frontRequests++
            }
        }
        // Without a menu bar / tray (e.g. a Linux desktop without one) closing the window quits.
        val keepsRunningInTray = isTraySupported
        if (keepsRunningInTray) {
            Tray(
                icon = rememberVectorPainter(RedraftTrayIcon),
                tooltip = "Redraft",
                onAction = { showRequests.tryEmit(Unit) },
                menu = {
                    Item("クリップボードを英訳・校正", onClick = { handle(QuickAccessCommand.Clipboard) })
                    Item("Redraft を開く", onClick = { handle(QuickAccessCommand.Open) })
                    Separator()
                    Item("終了", onClick = ::exitApplication)
                },
            )
        }
        Window(
            onCloseRequest = { if (keepsRunningInTray) isVisible = false else exitApplication() },
            visible = isVisible,
            title = "Redraft",
        ) {
            LaunchedEffect(frontRequests) {
                if (frontRequests > 0) {
                    window.toFront()
                    window.requestFocus()
                }
            }
            RedraftApp()
        }
    }
}
