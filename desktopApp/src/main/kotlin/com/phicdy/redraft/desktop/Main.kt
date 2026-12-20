package com.phicdy.redraft.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import com.phicdy.redraft.shared.ui.RedraftApp
import com.phicdy.redraft.shared.ui.di.redraftModules
import com.phicdy.redraft.shared.ui.quick.QuickAccessCommand
import com.phicdy.redraft.shared.ui.quick.QuickRunRequests
import com.phicdy.redraft.shared.ui.quick.RedraftTrayIcon
import com.phicdy.redraft.shared.ui.quick.parseQuickAccessUri
import com.phicdy.redraft.shared.ui.quick.readClipboardText
import com.phicdy.redraft.shared.ui.report.AutoWeeklyReport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import org.koin.core.context.startKoin
import javax.imageio.ImageIO
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Waits a little after start so the first check does not compete with opening the window. */
private val AUTO_REPORT_FIRST_CHECK: Duration = 30.seconds
private val AUTO_REPORT_INTERVAL: Duration = 1.hours

fun main() {
    val koin = startKoin {
        modules(redraftModules)
    }.koin
    val quickRuns = koin.get<QuickRunRequests>()
    val autoWeeklyReport = koin.get<AutoWeeklyReport>()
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
        val trayState = rememberTrayState()
        // Last week's report is created while the app runs, including when only the menu bar icon is left.
        LaunchedEffect(Unit) {
            delay(AUTO_REPORT_FIRST_CHECK)
            while (true) {
                autoWeeklyReport.runIfDueForNotification()?.let { content ->
                    trayState.sendNotification(Notification(content.title, content.message))
                }
                delay(AUTO_REPORT_INTERVAL)
            }
        }
        if (keepsRunningInTray) {
            Tray(
                icon = rememberVectorPainter(RedraftTrayIcon),
                state = trayState,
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
        val appIcon = remember { loadAppIcon() }
        Window(
            onCloseRequest = { if (keepsRunningInTray) isVisible = false else exitApplication() },
            visible = isVisible,
            title = "Redraft",
            icon = appIcon,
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

/** The app icon for the window and, when run from Gradle, the Dock; packaged apps use icons/ instead. */
private fun loadAppIcon(): Painter? = Thread.currentThread().contextClassLoader
    .getResource("icon.png")
    ?.let(ImageIO::read)
    ?.let { image -> BitmapPainter(image.toComposeImageBitmap()) }
