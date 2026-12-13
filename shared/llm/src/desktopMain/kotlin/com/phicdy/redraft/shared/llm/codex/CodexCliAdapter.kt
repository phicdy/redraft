package com.phicdy.redraft.shared.llm.codex

import com.phicdy.redraft.shared.llm.LlmAdapter
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.llm.LlmException
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.LlmResult
import com.phicdy.redraft.shared.llm.TokenUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Runs the local Codex CLI for each request:
 * `codex exec --ephemeral --sandbox read-only --skip-git-repo-check --json --output-schema <schema> -o <out> -`.
 *
 * Codex reads its own login and `~/.codex/config.toml`, so work authentication configured there
 * (model provider, proxy, SSO) applies as is. The prompt goes in on stdin, so input text never
 * shows up in the process list. Codex runs in an empty temporary directory with a read-only sandbox,
 * so it cannot touch the user's files. The model is passed only when the user set one.
 *
 * @param launcher the command that starts `codex`; by default a login shell, see [defaultCodexLauncher].
 */
class CodexCliAdapter(
    private val connectionSource: LlmConnectionSource,
    private val launcher: List<String> = defaultCodexLauncher(),
    private val timeout: Duration = DEFAULT_TIMEOUT,
) : LlmAdapter {
    override suspend fun complete(request: LlmRequest): LlmResult<String> = withContext(Dispatchers.IO) {
        val config = connectionSource.current().config
        val model = (request.model ?: config.defaultModel).trim().takeIf { it.isNotEmpty() }
        val tempDir = Files.createTempDirectory("redraft-codex").toFile()
        try {
            val workDir = File(tempDir, "work").apply { mkdirs() }
            val schemaFile = File(tempDir, "schema.json")
            schemaFile.writeText(Json.encodeToString(JsonObject.serializer(), request.schema.schema))
            val outputFile = File(tempDir, "output.json")
            val stderrFile = File(tempDir, "stderr.txt")

            val command = launcher + codexExecArguments(model, workDir, schemaFile, outputFile)
            val process = start(command, workDir, stderrFile)
            val lines = run(process, prompt(request))
            val events = CodexEvents.parse(lines)
            val exitCode = process.exitValue()
            val stderr = stderrFile.readTextOrNull()?.trim()?.takeLast(MAX_ERROR_LENGTH)?.ifEmpty { null }

            if (exitCode == COMMAND_NOT_FOUND) throw LlmException(LlmError.LocalCommandUnavailable(stderr))
            if (exitCode != 0 || events.failure != null) {
                throw LlmException(LlmError.LocalCommandFailed(exitCode, events.failure ?: stderr))
            }
            val output = outputFile.readTextOrNull()?.trim()?.ifEmpty { null }
                ?: events.lastAgentMessage?.trim()?.ifEmpty { null }
                ?: throw LlmException(LlmError.UnexpectedResponse("Codex returned no final message"))
            LlmResult(
                output = output,
                usage = events.usage ?: TokenUsage(inputTokens = 0, outputTokens = 0),
                model = model ?: CodexDefaults.CONFIGURED_MODEL_LABEL,
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun start(command: List<String>, workDir: File, stderrFile: File): Process = try {
        ProcessBuilder(command)
            .directory(workDir)
            .redirectError(stderrFile)
            .start()
    } catch (e: IOException) {
        throw LlmException(LlmError.LocalCommandUnavailable(e.message), e)
    }

    /** Writes the prompt, collects stdout and waits for exit. The process tree is killed on timeout or cancellation. */
    private suspend fun run(process: Process, prompt: String): List<String> = try {
        coroutineScope {
            val stdout = async(Dispatchers.IO) { process.inputStream.bufferedReader().readLines() }
            try {
                try {
                    process.outputStream.bufferedWriter().use { it.write(prompt) }
                } catch (e: IOException) {
                    // The process exited before reading stdin; its exit code and stderr explain why.
                }
                withTimeout(timeout) { process.onExit().await() }
                stdout.await()
            } finally {
                // Killing the process also ends the blocking stdout read, so the scope can finish.
                if (process.isAlive) {
                    process.descendants().forEach { it.destroyForcibly() }
                    process.destroyForcibly()
                }
            }
        }
    } catch (e: TimeoutCancellationException) {
        throw LlmException(LlmError.Timeout, e)
    }

    private fun File.readTextOrNull(): String? = if (exists()) readText() else null

    private companion object {
        val DEFAULT_TIMEOUT: Duration = 5.minutes

        /** Exit status of a shell that cannot find the command. */
        const val COMMAND_NOT_FOUND = 127
        const val MAX_ERROR_LENGTH = 1_000
    }
}

internal fun codexExecArguments(model: String?, workDir: File, schemaFile: File, outputFile: File): List<String> =
    buildList {
        add("exec")
        add("--ephemeral")
        add("--sandbox")
        add("read-only")
        add("--skip-git-repo-check")
        add("--json")
        add("--color")
        add("never")
        add("--cd")
        add(workDir.absolutePath)
        add("--output-schema")
        add(schemaFile.absolutePath)
        add("--output-last-message")
        add(outputFile.absolutePath)
        if (model != null) {
            add("--model")
            add(model)
        }
        // Read the prompt from stdin.
        add("-")
    }

/** The request as one prompt: Codex has its own system prompt, so the instructions are part of the message. */
internal fun prompt(request: LlmRequest): String = buildString {
    appendLine(request.instructions.trim())
    appendLine()
    appendLine(
        "Answer directly with the final JSON that matches the output schema. " +
            "Do not run commands, read files or use any tools.",
    )
    appendLine()
    appendLine("<input>")
    appendLine(request.input)
    append("</input>")
}

/**
 * Starts `codex` through the user's login shell, so it is found on the PATH and sees the
 * environment from the user's profile even when the app was opened from the Dock or Finder,
 * which do not inherit a terminal's environment.
 */
fun defaultCodexLauncher(): List<String> {
    val isMac = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)
    val shell = System.getenv("SHELL")?.takeIf { it.isNotBlank() } ?: if (isMac) "/bin/zsh" else "/bin/sh"
    return listOf(shell, "-l", "-c", "exec codex \"\$@\"", "codex")
}
