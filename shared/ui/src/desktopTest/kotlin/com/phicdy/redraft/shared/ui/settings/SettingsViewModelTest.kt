package com.phicdy.redraft.shared.ui.settings

import com.phicdy.redraft.shared.data.ApiKeyStore
import com.phicdy.redraft.shared.data.ConnectionSettings
import com.phicdy.redraft.shared.data.ConnectionSettingsRepository
import com.phicdy.redraft.shared.data.InMemoryApiKeyStore
import com.phicdy.redraft.shared.llm.anthropic.AnthropicDefaults
import com.phicdy.redraft.shared.llm.codex.CodexDefaults
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    /** Keeps each provider's values like the real repository; [state] is the selected provider's. */
    private class FakeSettingsRepository(initial: ConnectionSettings = ConnectionSettings()) :
        ConnectionSettingsRepository {
        val state = MutableStateFlow(initial)
        val others = mutableMapOf<String, ConnectionSettings>()
        var failSave = false
        override val settings: Flow<ConnectionSettings> = state

        override suspend fun settingsFor(providerId: String): ConnectionSettings =
            if ((state.value.providerId ?: OpenAiDefaults.CONFIG_ID) == providerId) {
                state.value.copy(providerId = providerId)
            } else {
                others[providerId] ?: ConnectionSettings(providerId = providerId)
            }

        override suspend fun save(settings: ConnectionSettings) {
            if (failSave) throw IllegalStateException("disk full")
            val previous = state.value
            others[previous.providerId ?: OpenAiDefaults.CONFIG_ID] = previous
            state.value = settings
        }
    }

    private class FailingKeyStore : ApiKeyStore {
        override suspend fun get(providerId: String): String? = null
        override suspend fun contains(providerId: String): Boolean = false
        override suspend fun put(providerId: String, apiKey: String): Unit = throw IllegalStateException("locked")
        override suspend fun remove(providerId: String): Unit = throw IllegalStateException("locked")
    }

    private val keyStore = InMemoryApiKeyStore()
    private val repository = FakeSettingsRepository()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(store: ApiKeyStore = keyStore): SettingsViewModel = SettingsViewModel(store, repository)

    @Test
    fun loadsDefaultsWhenNothingIsSaved(): TestResult = runTest {
        val state = viewModel().uiState.value

        assertFalse(state.isLoading)
        assertFalse(state.hasSavedApiKey)
        assertEquals(OpenAiDefaults.BASE_URL, state.baseUrl)
        assertEquals(OpenAiDefaults.MODEL, state.model)
        assertEquals("", state.apiKeyInput)
    }

    @Test
    fun loadsSavedValuesWithoutExposingTheKey(): TestResult = runTest {
        keyStore.put(OpenAiDefaults.CONFIG_ID, "sk-secret")
        repository.state.value = ConnectionSettings(baseUrl = "https://proxy.example.com/v1", model = "m")

        val state = viewModel().uiState.value

        assertTrue(state.hasSavedApiKey)
        assertEquals("", state.apiKeyInput)
        assertFalse("sk-secret" in state.toString())
        assertEquals("https://proxy.example.com/v1", state.baseUrl)
        assertEquals("m", state.model)
    }

    @Test
    fun savesKeyAndNormalizedSettings(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onApiKeyChange("  sk-new  ")
        viewModel.onBaseUrlChange(" https://proxy.example.com/v1/ ")
        viewModel.onModelChange(" test-model ")

        viewModel.onSave()

        val state = viewModel.uiState.value
        assertEquals("sk-new", keyStore.get(OpenAiDefaults.CONFIG_ID))
        assertEquals(
            ConnectionSettings(
                providerId = OpenAiDefaults.CONFIG_ID,
                baseUrl = "https://proxy.example.com/v1",
                model = "test-model",
            ),
            repository.state.value,
        )
        assertEquals("", state.apiKeyInput)
        assertTrue(state.hasSavedApiKey)
        assertEquals(SettingsMessage.Saved, state.message)
        assertFalse(state.isSaving)
    }

    @Test
    fun emptyKeyInputKeepsTheSavedKey(): TestResult = runTest {
        keyStore.put(OpenAiDefaults.CONFIG_ID, "sk-old")
        val viewModel = viewModel()
        viewModel.onModelChange("other-model")

        viewModel.onSave()

        assertEquals("sk-old", keyStore.get(OpenAiDefaults.CONFIG_ID))
        assertEquals("other-model", repository.state.value.model)
        assertTrue(viewModel.uiState.value.hasSavedApiKey)
    }

    @Test
    fun invalidInputIsNotSaved(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onApiKeyChange("sk with spaces")
        viewModel.onBaseUrlChange("http://proxy.example.com/v1")
        viewModel.onModelChange("")

        viewModel.onSave()

        val state = viewModel.uiState.value
        assertEquals(ApiKeyError.InvalidCharacters, state.apiKeyError)
        assertEquals(BaseUrlError.NotHttps, state.baseUrlError)
        assertEquals(ModelError.Blank, state.modelError)
        assertNull(state.message)
        assertNull(keyStore.get(OpenAiDefaults.CONFIG_ID))
        assertEquals(ConnectionSettings(), repository.state.value)
    }

    @Test
    fun editingAFieldClearsItsError(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onBaseUrlChange("http://x")
        viewModel.onSave()

        viewModel.onBaseUrlChange("https://x")

        assertNull(viewModel.uiState.value.baseUrlError)
    }

    @Test
    fun removesTheKey(): TestResult = runTest {
        keyStore.put(OpenAiDefaults.CONFIG_ID, "sk-old")
        val viewModel = viewModel()

        viewModel.onRemoveApiKey()

        assertNull(keyStore.get(OpenAiDefaults.CONFIG_ID))
        assertFalse(viewModel.uiState.value.hasSavedApiKey)
        assertEquals(SettingsMessage.ApiKeyRemoved, viewModel.uiState.value.message)
    }

    @Test
    fun storageFailuresAreReportedNotThrown(): TestResult = runTest {
        val viewModel = viewModel(store = FailingKeyStore())
        viewModel.onApiKeyChange("sk-new")

        viewModel.onSave()

        assertEquals(SettingsMessage.SaveFailed, viewModel.uiState.value.message)
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals("sk-new", viewModel.uiState.value.apiKeyInput)
    }

    @Test
    fun settingsSaveFailureIsReported(): TestResult = runTest {
        repository.failSave = true
        val viewModel = viewModel()

        viewModel.onSave()

        assertEquals(SettingsMessage.SaveFailed, viewModel.uiState.value.message)
    }

    @Test
    fun reloadDiscardsUnsavedEdits(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onApiKeyChange("sk-typed")
        viewModel.onModelChange("unsaved")

        viewModel.reload()

        assertEquals("", viewModel.uiState.value.apiKeyInput)
        assertEquals(OpenAiDefaults.MODEL, viewModel.uiState.value.model)
    }

    @Test
    fun selectingClaudeShowsItsDefaultsAndKeyStatus(): TestResult = runTest {
        keyStore.put(OpenAiDefaults.CONFIG_ID, "sk-openai")
        val viewModel = viewModel()
        viewModel.onModelChange("unsaved-edit")

        viewModel.onProviderSelect(AnthropicDefaults.CONFIG_ID)

        val state = viewModel.uiState.value
        assertEquals(AnthropicDefaults.CONFIG_ID, state.providerId)
        assertEquals(AnthropicDefaults.BASE_URL, state.baseUrl)
        assertEquals(AnthropicDefaults.MODEL, state.model)
        assertFalse(state.hasSavedApiKey)
        // Nothing is stored until saving.
        assertEquals(ConnectionSettings(), repository.state.value)
    }

    @Test
    fun savingClaudeSelectsItAndStoresItsKey(): TestResult = runTest {
        repository.state.value = ConnectionSettings(baseUrl = "https://proxy.example.com/v1", model = "gpt")
        val viewModel = viewModel()
        viewModel.onProviderSelect(AnthropicDefaults.CONFIG_ID)
        viewModel.onApiKeyChange("sk-ant-new")

        viewModel.onSave()

        assertEquals("sk-ant-new", keyStore.get(AnthropicDefaults.CONFIG_ID))
        assertNull(keyStore.get(OpenAiDefaults.CONFIG_ID))
        assertEquals(
            ConnectionSettings(
                providerId = AnthropicDefaults.CONFIG_ID,
                baseUrl = AnthropicDefaults.BASE_URL,
                model = AnthropicDefaults.MODEL,
            ),
            repository.state.value,
        )

        viewModel.onProviderSelect(OpenAiDefaults.CONFIG_ID)

        assertEquals("https://proxy.example.com/v1", viewModel.uiState.value.baseUrl)
        assertEquals("gpt", viewModel.uiState.value.model)
    }

    @Test
    fun reloadShowsTheSelectedProvider(): TestResult = runTest {
        keyStore.put(AnthropicDefaults.CONFIG_ID, "sk-ant")
        repository.state.value = ConnectionSettings(providerId = AnthropicDefaults.CONFIG_ID, model = "claude-opus-5-5")

        val state = viewModel().uiState.value

        assertEquals(AnthropicDefaults.CONFIG_ID, state.providerId)
        assertEquals(AnthropicDefaults.BASE_URL, state.baseUrl)
        assertEquals("claude-opus-5-5", state.model)
        assertTrue(state.hasSavedApiKey)
    }

    @Test
    fun removeKeyOnlyRemovesTheShownProvidersKey(): TestResult = runTest {
        keyStore.put(OpenAiDefaults.CONFIG_ID, "sk-openai")
        keyStore.put(AnthropicDefaults.CONFIG_ID, "sk-ant")
        val viewModel = viewModel()
        viewModel.onProviderSelect(AnthropicDefaults.CONFIG_ID)

        viewModel.onRemoveApiKey()

        assertNull(keyStore.get(AnthropicDefaults.CONFIG_ID))
        assertEquals("sk-openai", keyStore.get(OpenAiDefaults.CONFIG_ID))
    }

    @Test
    fun codexSavesWithoutKeyOrUrlAndAllowsABlankModel(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onProviderSelect(CodexDefaults.CONFIG_ID)
        assertTrue(viewModel.uiState.value.usesCodexCli)
        assertEquals("", viewModel.uiState.value.model)

        viewModel.onSave()

        assertEquals(SettingsMessage.Saved, viewModel.uiState.value.message)
        assertEquals(ConnectionSettings(providerId = CodexDefaults.CONFIG_ID), repository.state.value)
        assertNull(keyStore.get(CodexDefaults.CONFIG_ID))
        assertFalse(viewModel.uiState.value.canRemoveApiKey)
    }

    @Test
    fun codexStillRejectsAModelWithSpaces(): TestResult = runTest {
        val viewModel = viewModel()
        viewModel.onProviderSelect(CodexDefaults.CONFIG_ID)
        viewModel.onModelChange("gpt work")

        viewModel.onSave()

        assertEquals(ModelError.ContainsWhitespace, viewModel.uiState.value.modelError)
        assertEquals(ConnectionSettings(), repository.state.value)
    }
}
