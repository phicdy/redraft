package com.phicdy.redraft.shared.ui.di

import com.phicdy.redraft.shared.data.ApiKeyStore
import com.phicdy.redraft.shared.data.ConnectionSettings
import com.phicdy.redraft.shared.data.ConnectionSettingsRepository
import com.phicdy.redraft.shared.data.di.dataModule
import com.phicdy.redraft.shared.llm.LlmConnection
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmProviders
import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.di.llmModule
import com.phicdy.redraft.shared.ui.history.HistoryViewModel
import com.phicdy.redraft.shared.ui.main.MainViewModel
import com.phicdy.redraft.shared.ui.quick.QuickRunRequests
import com.phicdy.redraft.shared.ui.report.AutoWeeklyReport
import com.phicdy.redraft.shared.ui.report.ReportViewModel
import com.phicdy.redraft.shared.ui.report.WeeklyReportGenerator
import com.phicdy.redraft.shared.ui.review.ReviewViewModel
import com.phicdy.redraft.shared.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val uiModule: Module = module {
    viewModelOf(::MainViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::HistoryViewModel)
    viewModelOf(::ReportViewModel)
    viewModel { ReviewViewModel(repository = get()) }
    single<QuickRunRequests> { QuickRunRequests() }
    single<AutoWeeklyReport> {
        AutoWeeklyReport(generator = get(), reportRepository = get(), settings = get())
    }
    single<WeeklyReportGenerator> {
        WeeklyReportGenerator(historyRepository = get(), reportRepository = get(), reportWriter = get())
    }
}

/**
 * Supplies the LLM layer, which must not depend on the data layer, with the saved connection
 * settings and API key, read on every request.
 */
val connectionBridgeModule: Module = module {
    single<LlmConnectionSource> {
        val repository = get<ConnectionSettingsRepository>()
        val store = get<ApiKeyStore>()
        LlmConnectionSource {
            val config = repository.settings.first().toProviderConfig()
            LlmConnection(config = config, apiKey = store.get(config.id))
        }
    }
}

/** Applies the user's overrides on top of the selected provider's defaults. */
internal fun ConnectionSettings.toProviderConfig(): ProviderConfig {
    val defaults = LlmProviders.byId(providerId)
    return defaults.copy(
        baseUrl = baseUrl ?: defaults.baseUrl,
        defaultModel = model ?: defaults.defaultModel,
    )
}

/** All Koin modules, passed to startKoin by each app entry point. */
val redraftModules: List<Module> = listOf(llmModule, dataModule, connectionBridgeModule, uiModule)
