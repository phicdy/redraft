package com.phicdy.redraft.shared.ui.e2e

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.phicdy.redraft.shared.data.ConnectionSettings
import com.phicdy.redraft.shared.data.ConnectionSettingsRepository
import com.phicdy.redraft.shared.data.di.DATA_DIR_PROPERTY
import com.phicdy.redraft.shared.llm.LlmAdapter
import com.phicdy.redraft.shared.ui.RedraftApp
import com.phicdy.redraft.shared.ui.di.redraftModules
import com.phicdy.redraft.shared.ui.main.MainTestTags
import com.phicdy.redraft.shared.ui.main.SAMPLE_ENGLISH
import com.phicdy.redraft.shared.ui.main.SAMPLE_JAPANESE
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Drives the real app (real view models, Room database, settings and report generation) through
 * translate → proofread → history → weekly report and saves a screenshot of every step as
 * `E2E<step>.png` next to the preview screenshots, so CI posts them on the PR.
 *
 * The LLM is faked by default. To run against the real OpenAI API on a verification machine:
 * `REDRAFT_E2E_REAL_API=1 REDRAFT_OPENAI_API_KEY=sk-... ./gradlew :shared:ui:desktopTest --tests '*EndToEndScreenshotTest'`
 * For Claude, add `REDRAFT_E2E_PROVIDER=anthropic` and pass `REDRAFT_ANTHROPIC_API_KEY` instead.
 *
 * Settings and history go to a fresh temporary directory, never the user's real data.
 */
@OptIn(ExperimentalTestApi::class)
class EndToEndScreenshotTest {
    private val useRealApi = System.getenv(REAL_API_VARIABLE) == "1"
    private val timeoutMillis = if (useRealApi) REAL_API_TIMEOUT_MILLIS else FAKE_TIMEOUT_MILLIS
    private val outputDir = File(System.getProperty("redraft.screenshotDir") ?: "build/screenshots")
    private val dataDir: File = Files.createTempDirectory("redraft-e2e").toFile()
    private var previousDataDir: String? = null

    @BeforeTest
    fun setUp() {
        outputDir.mkdirs()
        previousDataDir = System.setProperty(DATA_DIR_PROPERTY, dataDir.absolutePath)
        val fakeLlm = module { single<LlmAdapter> { FakeLlmAdapter() } }
        startKoin {
            // A later definition of the same type overrides the earlier one.
            modules(if (useRealApi) redraftModules else redraftModules + fakeLlm)
        }
        System.getenv(PROVIDER_VARIABLE)?.takeIf { it.isNotBlank() }?.let { providerId ->
            runBlocking { GlobalContext.get().get<ConnectionSettingsRepository>().save(ConnectionSettings(providerId)) }
        }
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
        val previous = previousDataDir
        if (previous != null) System.setProperty(DATA_DIR_PROPERTY, previous) else System.clearProperty(DATA_DIR_PROPERTY)
        dataDir.deleteRecursively()
    }

    @Test
    fun translateProofreadHistoryAndReport() {
        runDesktopComposeUiTest(width = WIDTH_PX, height = HEIGHT_PX) { runFlow() }
    }

    private fun ComposeUiTest.runFlow() {
        val owner = TestOwner()
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(DENSITY),
                LocalLifecycleOwner provides owner,
                LocalViewModelStoreOwner provides owner,
            ) {
                RedraftApp()
            }
        }

        // Translate.
        onNode(hasSetTextAction()).performTextInput(SAMPLE_JAPANESE)
        capture("E2E01Input")
        onNode(hasText("英訳する")).performClick()
        awaitResult("E2E02Translated")
        onNode(hasTestTag(MainTestTags.RESULT)).performScrollTo()
        capture("E2E03TranslatedResult")

        // Proofread.
        onNode(hasSetTextAction()).performScrollTo().performTextClearance()
        onNode(hasSetTextAction()).performTextInput(SAMPLE_ENGLISH)
        onNode(hasText("校正する")).performClick()
        awaitResult("E2E04Proofread")
        onNode(hasTestTag(MainTestTags.RESULT)).performScrollTo()
        capture("E2E05ProofreadResult")

        // History: both entries, then the translation's detail.
        onNode(hasText("履歴")).performClick()
        awaitNode(hasText(SAMPLE_ENGLISH.take(PREFIX_LENGTH), substring = true), "E2E06History")
        capture("E2E06History")
        onAllNodes(hasText(SAMPLE_JAPANESE.take(PREFIX_LENGTH), substring = true)).onFirst().performClick()
        awaitNode(hasText("文法ポイント"), "E2E07HistoryDetail")
        capture("E2E07HistoryDetail")
        onNode(hasText("戻る")).performClick()
        onNode(hasText("戻る")).performClick()

        // Weekly report for the current week, which holds the two entries above.
        onNode(hasText("レポート")).performClick()
        onNode(hasText("今週（途中）")).performClick()
        onNode(hasText("レポートを作成")).performClick()
        awaitNode(hasText("まとめ"), "E2E08Report")
        capture("E2E08Report")
        onNode(hasText("戻る")).performClick()
        awaitNode(hasText("週次レポート"), "E2E09ReportList")
        capture("E2E09ReportList")
        owner.viewModelStore.clear()
    }

    /** Waits until the main screen shows a result; fails with a screenshot when it shows an error. */
    private fun ComposeUiTest.awaitResult(name: String) {
        awaitNode(hasTestTag(MainTestTags.RESULT) or hasTestTag(MainTestTags.ERROR), name)
        if (onAllNodes(hasTestTag(MainTestTags.ERROR)).fetchSemanticsNodes().isNotEmpty()) {
            capture("${name}_Failed")
            fail("$name: the request failed; see ${name}_Failed.png")
        }
        capture(name)
    }

    private fun ComposeUiTest.awaitNode(matcher: SemanticsMatcher, name: String) {
        try {
            waitUntil(timeoutMillis = timeoutMillis) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            // waitUntil throws ComposeTimeoutException, which is not an AssertionError.
            capture("${name}_Timeout")
            throw e
        }
    }

    private fun ComposeUiTest.capture(name: String) {
        waitForIdle()
        val file = File(outputDir, "$name.png")
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
        assertTrue(file.length() > 0, "Failed to write ${file.name}")
    }

    /** Lifecycle and view model owner for the app, as a window provides in the real app. */
    private class TestOwner : LifecycleOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore = ViewModelStore()
    }

    private companion object {
        const val REAL_API_VARIABLE = "REDRAFT_E2E_REAL_API"
        const val PROVIDER_VARIABLE = "REDRAFT_E2E_PROVIDER"
        const val FAKE_TIMEOUT_MILLIS = 10_000L
        const val REAL_API_TIMEOUT_MILLIS = 180_000L
        const val PREFIX_LENGTH = 12

        // 600 x 1000 dp, a desktop window size, rendered at 1.6x.
        const val DENSITY = 1.6f
        const val WIDTH_PX = 960
        const val HEIGHT_PX = 1600
    }
}
