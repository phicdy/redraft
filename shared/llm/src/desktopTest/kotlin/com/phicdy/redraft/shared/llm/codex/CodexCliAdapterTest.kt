package com.phicdy.redraft.shared.llm.codex

import com.phicdy.redraft.shared.llm.LlmConnection
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.llm.LlmException
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.TokenUsage
import com.phicdy.redraft.shared.llm.prompt.Prompts
import com.phicdy.redraft.shared.llm.prompt.WritingContext
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Runs the adapter against fake `codex` shell scripts that record what they were given. */
class CodexCliAdapterTest {
    private val dir: File = Files.createTempDirectory("codex-test").toFile()
    private val request: LlmRequest = Prompts.proofread(input = "I look forward to see you.", context = WritingContext())

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** A fake codex: saves its arguments, stdin and schema, then runs [body] with `$out` set to the `-o` path. */
    private fun fakeCodex(body: String): List<String> {
        val script = File(dir, "codex")
        script.writeText(
            """
            #!/bin/sh
            printf '%s\n' "${'$'}@" > "${dir.absolutePath}/args.txt"
            out=""; schema=""; prev=""
            for a in "${'$'}@"; do
              [ "${'$'}prev" = "--output-last-message" ] && out="${'$'}a"
              [ "${'$'}prev" = "--output-schema" ] && schema="${'$'}a"
              prev="${'$'}a"
            done
            cp "${'$'}schema" "${dir.absolutePath}/schema.json"
            pwd > "${dir.absolutePath}/pwd.txt"
            cat > "${dir.absolutePath}/stdin.txt"
            $body
            """.trimIndent() + "\n",
        )
        script.setExecutable(true)
        return listOf(script.absolutePath)
    }

    private fun adapter(launcher: List<String>, model: String = CodexDefaults.MODEL): CodexCliAdapter =
        CodexCliAdapter(
            connectionSource = LlmConnectionSource {
                LlmConnection(CodexDefaults.config.copy(defaultModel = model), apiKey = null)
            },
            launcher = launcher,
            timeout = 2.seconds,
        )

    private fun recorded(name: String): String = File(dir, name).readText()

    @Test
    fun runsCodexExecReadOnlyWithSchemaAndPromptOnStdin(): TestResult = runTest {
        val launcher = fakeCodex(
            """
            echo 'profile output that is not JSON'
            echo '{"type":"thread.started","thread_id":"t1"}'
            printf '%s' '{"corrected_text":"ok"}' > "${'$'}out"
            echo '{"type":"turn.completed","usage":{"input_tokens":120,"cached_input_tokens":100,"output_tokens":30}}'
            """.trimIndent(),
        )

        val result = adapter(launcher).complete(request)

        assertEquals("{\"corrected_text\":\"ok\"}", result.output)
        assertEquals(TokenUsage(inputTokens = 120, outputTokens = 30), result.usage)
        assertEquals(CodexDefaults.CONFIGURED_MODEL_LABEL, result.model)
        val args = recorded("args.txt").lines()
        assertEquals("exec", args.first())
        assertTrue(listOf("--sandbox", "read-only").let { flag -> args.windowed(2).any { it == flag } })
        assertTrue("--ephemeral" in args && "--skip-git-repo-check" in args && "--json" in args)
        assertFalse("--model" in args, "Codex's configured model is used when none is set")
        assertEquals("-", args.last { it.isNotEmpty() })
        assertEquals(request.schema.schema, Json.parseToJsonElement(recorded("schema.json")))
        val stdin = recorded("stdin.txt")
        assertTrue(request.instructions.trim() in stdin)
        assertTrue("I look forward to see you." in stdin)
        assertTrue(File(recorded("pwd.txt").trim()).name == "work")
    }

    @Test
    fun passesTheModelWhenSet(): TestResult = runTest {
        val launcher = fakeCodex("""printf '%s' '{}' > "${'$'}out"""")

        val result = adapter(launcher, model = "gpt-work").complete(request)

        assertTrue(listOf("--model", "gpt-work") in recorded("args.txt").lines().windowed(2))
        assertEquals("gpt-work", result.model)
    }

    @Test
    fun fallsBackToTheLastAgentMessage(): TestResult = runTest {
        val launcher = fakeCodex(
            """echo '{"type":"item.completed","item":{"id":"i1","type":"agent_message","text":"{\"a\":1}"}}'""",
        )

        assertEquals("{\"a\":1}", adapter(launcher).complete(request).output)
    }

    @Test
    fun failedTurnReportsCodexsMessage(): TestResult = runTest {
        val launcher = fakeCodex(
            """
            echo '{"type":"turn.failed","error":{"message":"You are not logged in. Run codex login."}}'
            exit 1
            """.trimIndent(),
        )

        val error = assertFailsWith<LlmException> { adapter(launcher).complete(request) }.error

        assertEquals(LlmError.LocalCommandFailed(1, "You are not logged in. Run codex login."), error)
    }

    @Test
    fun nonZeroExitWithoutEventsReportsStderr(): TestResult = runTest {
        val launcher = fakeCodex("""echo 'error: unexpected argument' >&2; exit 2""")

        val error = assertFailsWith<LlmException> { adapter(launcher).complete(request) }.error

        assertEquals(LlmError.LocalCommandFailed(2, "error: unexpected argument"), error)
    }

    @Test
    fun missingCommandIsUnavailable(): TestResult = runTest {
        val notFoundInShell = fakeCodex("""echo 'codex: command not found' >&2; exit 127""")
        val missingBinary = listOf(File(dir, "missing-codex").absolutePath)

        assertIs<LlmError.LocalCommandUnavailable>(
            assertFailsWith<LlmException> { adapter(notFoundInShell).complete(request) }.error,
        )
        assertIs<LlmError.LocalCommandUnavailable>(
            assertFailsWith<LlmException> { adapter(missingBinary).complete(request) }.error,
        )
    }

    @Test
    fun timeoutKillsTheProcess(): TestResult = runTest {
        val launcher = fakeCodex("""echo ${'$'}${'$'} > "${dir.absolutePath}/pid.txt"; sleep 30""")

        val error = assertFailsWith<LlmException> { adapter(launcher).complete(request) }.error

        assertEquals(LlmError.Timeout, error)
        val pid = recorded("pid.txt").trim().toLong()
        val isAlive = { ProcessHandle.of(pid).map { it.isAlive }.orElse(false) }
        // destroyForcibly does not wait, so give the OS a moment to reap the process.
        repeat(50) { if (isAlive()) Thread.sleep(100) }
        assertFalse(isAlive(), "The codex process must be killed")
    }

    @Test
    fun defaultLauncherUsesALoginShell() {
        val launcher = defaultCodexLauncher()

        assertEquals(listOf("-l", "-c", "exec codex \"\$@\"", "codex"), launcher.drop(1))
    }
}
