package com.phicdy.redraft.shared.llm.http

import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.llm.LlmException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.io.IOException

/**
 * Maps transport failures to [LlmError] for every adapter.
 * Coroutine cancellation is not an IOException and passes through.
 */
internal inline fun <T> guardTransport(block: () -> T): T = try {
    block()
} catch (e: HttpRequestTimeoutException) {
    throw LlmException(LlmError.Timeout, e)
} catch (e: ConnectTimeoutException) {
    throw LlmException(LlmError.Timeout, e)
} catch (e: SocketTimeoutException) {
    throw LlmException(LlmError.Timeout, e)
} catch (e: IOException) {
    throw LlmException(LlmError.Network(e.message), e)
}
