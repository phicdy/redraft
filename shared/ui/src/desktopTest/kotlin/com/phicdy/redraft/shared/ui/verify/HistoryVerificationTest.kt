package com.phicdy.redraft.shared.ui.verify

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isRoot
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
import com.phicdy.redraft.shared.llm.LlmAdapter
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.LlmResult
import com.phicdy.redraft.shared.llm.TokenUsage
import com.phicdy.redraft.shared.llm.di.llmJson
import com.phicdy.redraft.shared.model.ProofreadResult
import com.phicdy.redraft.shared.model.TranslationResult
import com.phicdy.redraft.shared.ui.RedraftApp
import com.phicdy.redraft.shared.ui.di.redraftModules
import com.phicdy.redraft.shared.ui.main.SAMPLE_ENGLISH
import com.phicdy.redraft.shared.ui.main.SAMPLE_JAPANESE
import com.phicdy.redraft.shared.ui.main.sampleProofread
import com.phicdy.redraft.shared.ui.main.sampleTranslation
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Temporary verification of the merged history feature (not for merging). Runs the real app
 * with the real Room file database under XDG_DATA_HOME and a fake LLM, then restarts it to check
 * that history survives a restart and a deleted entry stays deleted.
 */
@OptIn(ExperimentalTestApi::class)
class HistoryVerificationTest {
    private val outputDir = File(System.getProperty("redraft.verifyDir") ?: "build/verify").also { it.mkdirs() }

    // Run each phase in its own Gradle invocation (a new JVM), as a real app restart would be.

    /** Phase 1: two requests, browse history, delete the proofreading entry, search. */
    @Test
    fun phase1CreateBrowseDelete() {
        session { owner ->
            onNode(hasSetTextAction()).performTextInput(SAMPLE_JAPANESE)
            onNode(hasText("英訳する")).performClick()
            awaitText("文法ポイント", "D01Translated")
            capture("D01Translated")

            onNode(hasSetTextAction()).performScrollTo().performTextClearance()
            onNode(hasSetTextAction()).performTextInput(SAMPLE_ENGLISH)
            onNode(hasText("校正する")).performClick()
            awaitText("修正後", "D02Proofread")
            capture("D02Proofread")

            onNode(hasText("履歴")).performClick()
            awaitText(SAMPLE_ENGLISH.take(PREFIX), "D03History", substring = true)
            awaitText(SAMPLE_JAPANESE.take(PREFIX), "D03History", substring = true)
            capture("D03History")

            onAllNodes(hasText(SAMPLE_JAPANESE.take(PREFIX), substring = true)).onFirst().performClick()
            awaitText("文法ポイント", "D04TranslationDetail")
            capture("D04TranslationDetail")
            onNode(hasText("戻る")).performClick()

            onAllNodes(hasText(SAMPLE_ENGLISH.take(PREFIX), substring = true)).onFirst().performClick()
            awaitText("削除", "D05ProofreadDetail")
            capture("D05ProofreadDetail")
            onNode(hasText("削除")).performClick()
            awaitText("この履歴を削除しますか？", "D06DeleteDialog")
            capture("D06DeleteDialog")
            // The dialog's confirm button is the last "削除" (the top bar action comes first).
            onAllNodes(hasText("削除")).onLast().performClick()
            awaitGone(SAMPLE_ENGLISH.take(PREFIX), "D07AfterDelete")
            capture("D07AfterDelete")

            onNode(hasSetTextAction()).performTextInput("Friday")
            awaitText(SAMPLE_JAPANESE.take(PREFIX), "D08SearchHit", substring = true)
            capture("D08SearchHit")
            onNode(hasSetTextAction()).performTextClearance()
            onNode(hasSetTextAction()).performTextInput("zzzz")
            awaitGone(SAMPLE_JAPANESE.take(PREFIX), "D09SearchMiss")
            capture("D09SearchMiss")
            owner.viewModelStore.clear()
        }
    }

    /** Phase 2: after a restart the translation is still there and the deleted entry is not. */
    @Test
    fun phase2AfterRestart() {
        session { owner ->
            onNode(hasText("履歴")).performClick()
            awaitText(SAMPLE_JAPANESE.take(PREFIX), "D10AfterRestart", substring = true)
            capture("D10AfterRestart")
            assertEquals(
                0,
                onAllNodes(hasText(SAMPLE_ENGLISH.take(PREFIX), substring = true)).fetchSemanticsNodes().size,
                "The deleted entry came back after a restart",
            )
            owner.viewModelStore.clear()
        }
    }

    private fun session(block: ComposeUiTest.(TestOwner) -> Unit) {
        startKoin { modules(redraftModules + module { single<LlmAdapter> { FakeAdapter() } }) }
        try {
            runDesktopComposeUiTest(width = WIDTH_PX, height = HEIGHT_PX) {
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
                block(owner)
            }
        } finally {
            stopKoin()
        }
    }

    private fun ComposeUiTest.awaitText(text: String, name: String, substring: Boolean = false) {
        await(name) { onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.awaitGone(text: String, name: String) {
        await(name) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty() }
    }

    private fun ComposeUiTest.await(name: String, condition: () -> Boolean) {
        try {
            waitUntil(timeoutMillis = TIMEOUT_MILLIS, condition = condition)
        } catch (e: Throwable) {
            capture("${name}_Timeout")
            throw e
        }
    }

    private fun ComposeUiTest.capture(name: String) {
        waitForIdle()
        // A dialog is a second root; capture every root.
        val roots = onAllNodes(isRoot())
        roots.fetchSemanticsNodes().indices.forEach { index ->
            val suffix = if (index == 0) "" else "_Root$index"
            ImageIO.write(roots[index].captureToImage().toAwtImage(), "png", File(outputDir, "$name$suffix.png"))
        }
    }

    private class FakeAdapter : LlmAdapter {
        override suspend fun complete(request: LlmRequest): LlmResult<String> {
            val output = when (request.schema.name) {
                "translation_result" -> llmJson.encodeToString(TranslationResult.serializer(), sampleTranslation)
                "proofread_result" -> llmJson.encodeToString(ProofreadResult.serializer(), sampleProofread)
                else -> error("Unexpected schema ${request.schema.name}")
            }
            return LlmResult(output = output, usage = TokenUsage(1_000, 500), model = "fake-verify")
        }
    }

    private class TestOwner : LifecycleOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore = ViewModelStore()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val PREFIX = 12
        const val DENSITY = 1.6f
        const val WIDTH_PX = 960
        const val HEIGHT_PX = 1600
    }
}
