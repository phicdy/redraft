package com.phicdy.redraft.shared.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phicdy.redraft.shared.data.ApiKeyStore
import com.phicdy.redraft.shared.data.ConnectionSettings
import com.phicdy.redraft.shared.data.ConnectionSettingsRepository
import com.phicdy.redraft.shared.llm.LlmProviders
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class SettingsViewModel(
    private val apiKeyStore: ApiKeyStore,
    private val settingsRepository: ConnectionSettingsRepository,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = mutableUiState.asStateFlow()

    /** The running load; a newer one (reload or provider switch) cancels it so it cannot overwrite the newer state. */
    private var loadJob: Job? = null

    init {
        reload()
    }

    /** Loads the saved values and discards unsaved edits, errors and messages. */
    fun reload() {
        mutableUiState.value = SettingsUiState(isLoading = true)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = runCatchingNonCancellation {
                val settings = settingsRepository.settings.first()
                loadedState(LlmProviders.byId(settings.providerId).id, settings)
            }
            mutableUiState.value = loaded ?: SettingsUiState(isLoading = false, message = SettingsMessage.LoadFailed)
        }
    }

    /**
     * Shows the saved values of another provider. Nothing is stored until [onSave], which also makes
     * it the provider used for the whole app. Unsaved edits of the previous provider are dropped.
     */
    fun onProviderSelect(providerId: String) {
        val state = uiState.value
        if (state.isLoading || state.isSaving || providerId == state.providerId) return
        mutableUiState.value = SettingsUiState(isLoading = true, providerId = providerId)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = runCatchingNonCancellation {
                loadedState(providerId, settingsRepository.settingsFor(providerId))
            }
            mutableUiState.value = loaded
                ?: SettingsUiState(isLoading = false, providerId = providerId, message = SettingsMessage.LoadFailed)
        }
    }

    private suspend fun loadedState(providerId: String, settings: ConnectionSettings): SettingsUiState {
        val defaults = LlmProviders.byId(providerId)
        return SettingsUiState(
            isLoading = false,
            providerId = providerId,
            hasSavedApiKey = apiKeyStore.contains(providerId),
            baseUrl = settings.baseUrl ?: defaults.baseUrl,
            model = settings.model ?: defaults.defaultModel,
        )
    }

    fun onApiKeyChange(value: String) {
        mutableUiState.update { it.copy(apiKeyInput = value, apiKeyError = null, message = null) }
    }

    fun onBaseUrlChange(value: String) {
        mutableUiState.update { it.copy(baseUrl = value, baseUrlError = null, message = null) }
    }

    fun onModelChange(value: String) {
        mutableUiState.update { it.copy(model = value, modelError = null, message = null) }
    }

    fun onSave() {
        val state = uiState.value
        if (!state.canSave) return
        val codex = state.usesCodexCli
        val newKey = if (codex) "" else state.apiKeyInput.trim()
        val apiKeyError = if (newKey.isEmpty()) null else validateApiKey(newKey)
        val baseUrlError = if (codex) null else validateBaseUrl(state.baseUrl)
        // A blank model is allowed for Codex: its configured model is used then.
        val modelError = if (codex && state.model.isBlank()) null else validateModel(state.model)
        if (apiKeyError != null || baseUrlError != null || modelError != null) {
            mutableUiState.update {
                it.copy(
                    apiKeyError = apiKeyError,
                    baseUrlError = baseUrlError,
                    modelError = modelError,
                    message = null,
                )
            }
            return
        }

        val providerId = state.providerId
        val baseUrl = if (codex) "" else normalizeBaseUrl(state.baseUrl)
        val model = state.model.trim()
        mutableUiState.update { it.copy(isSaving = true, message = null) }
        viewModelScope.launch {
            val saved = runCatchingNonCancellation {
                if (newKey.isNotEmpty()) apiKeyStore.put(providerId, newKey)
                settingsRepository.save(
                    ConnectionSettings(
                        providerId = providerId,
                        baseUrl = baseUrl.ifEmpty { null },
                        model = model.ifEmpty { null },
                    ),
                )
            }
            mutableUiState.update {
                if (saved != null) {
                    it.copy(
                        isSaving = false,
                        apiKeyInput = "",
                        hasSavedApiKey = it.hasSavedApiKey || newKey.isNotEmpty(),
                        baseUrl = baseUrl,
                        model = model,
                        message = SettingsMessage.Saved,
                    )
                } else {
                    it.copy(isSaving = false, message = SettingsMessage.SaveFailed)
                }
            }
        }
    }

    fun onRemoveApiKey() {
        val state = uiState.value
        if (!state.canRemoveApiKey) return
        mutableUiState.update { it.copy(isSaving = true, message = null) }
        viewModelScope.launch {
            val removed = runCatchingNonCancellation { apiKeyStore.remove(state.providerId) }
            mutableUiState.update {
                if (removed != null) {
                    it.copy(
                        isSaving = false,
                        apiKeyInput = "",
                        apiKeyError = null,
                        hasSavedApiKey = false,
                        message = SettingsMessage.ApiKeyRemoved,
                    )
                } else {
                    it.copy(isSaving = false, message = SettingsMessage.RemoveFailed)
                }
            }
        }
    }
}

/** Returns null on failure. Storage errors are shown as a message instead of crashing the app. */
private inline fun <T : Any> runCatchingNonCancellation(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
