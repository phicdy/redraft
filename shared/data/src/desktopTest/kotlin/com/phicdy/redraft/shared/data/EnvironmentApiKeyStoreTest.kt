package com.phicdy.redraft.shared.data

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnvironmentApiKeyStoreTest {
    private val delegate = InMemoryApiKeyStore()

    private fun store(environment: Map<String, String>): EnvironmentApiKeyStore = EnvironmentApiKeyStore(
        delegate = delegate,
        variableNames = mapOf("openai" to "REDRAFT_OPENAI_API_KEY"),
        getenv = environment::get,
    )

    @Test
    fun environmentKeyWinsOverStoredKey(): TestResult = runTest {
        delegate.put("openai", "sk-stored")
        val store = store(mapOf("REDRAFT_OPENAI_API_KEY" to " sk-env \n"))

        assertEquals("sk-env", store.get("openai"))
        assertTrue(store.contains("openai"))
    }

    @Test
    fun fallsBackToDelegateWhenVariableIsUnsetOrBlank(): TestResult = runTest {
        delegate.put("openai", "sk-stored")

        assertEquals("sk-stored", store(emptyMap()).get("openai"))
        assertEquals("sk-stored", store(mapOf("REDRAFT_OPENAI_API_KEY" to "  ")).get("openai"))
    }

    @Test
    fun providersWithoutVariableUseDelegateOnly(): TestResult = runTest {
        val store = store(mapOf("REDRAFT_OPENAI_API_KEY" to "sk-env"))

        assertNull(store.get("other"))
        assertFalse(store.contains("other"))
    }

    @Test
    fun putAndRemoveOnlyChangeDelegate(): TestResult = runTest {
        val store = store(mapOf("REDRAFT_OPENAI_API_KEY" to "sk-env"))

        store.put("openai", "sk-new")
        assertEquals("sk-new", delegate.get("openai"))
        assertEquals("sk-env", store.get("openai"))

        store.remove("openai")
        assertNull(delegate.get("openai"))
        assertEquals("sk-env", store.get("openai"))
    }
}
