package com.phicdy.redraft.shared.data.di

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import com.phicdy.redraft.shared.data.ApiKeyStore
import com.phicdy.redraft.shared.data.EnvironmentApiKeyStore
import com.phicdy.redraft.shared.data.InMemoryApiKeyStore
import com.phicdy.redraft.shared.data.MacKeychainApiKeyStore
import com.phicdy.redraft.shared.data.history.db.HISTORY_DATABASE_FILE_NAME
import com.phicdy.redraft.shared.data.history.db.HistoryDatabase
import com.phicdy.redraft.shared.data.history.db.buildHistoryDatabase
import kotlinx.coroutines.Dispatchers
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

internal actual val platformDataModule: Module = module {
    single<ApiKeyStore> {
        // Keychain on macOS. Elsewhere (Linux CI, headless verification) keys typed in settings are
        // kept in memory only, so no plaintext key is written to disk. On every desktop platform
        // REDRAFT_OPENAI_API_KEY takes precedence, which lets headless runs start with a key.
        val stored = if (isMacOs()) MacKeychainApiKeyStore() else InMemoryApiKeyStore()
        EnvironmentApiKeyStore(
            delegate = stored,
            variableNames = mapOf(EnvironmentApiKeyStore.OPENAI_PROVIDER_ID to EnvironmentApiKeyStore.OPENAI_VARIABLE),
        )
    }
    single<DataStore<Preferences>> {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { File(settingsDirectory(), SETTINGS_FILE_NAME).also { it.parentFile?.mkdirs() } },
        )
    }
    single<HistoryDatabase> {
        val file = File(dataDirectory(), HISTORY_DATABASE_FILE_NAME).also { it.parentFile?.mkdirs() }
        Room.databaseBuilder<HistoryDatabase>(name = file.absolutePath)
            .buildHistoryDatabase(queryContext = Dispatchers.IO)
    }
}

private fun isMacOs(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)

/**
 * System property that moves settings and history into one directory, so verification runs and
 * tests never touch the user's real data: `-Dredraft.dataDir=/tmp/redraft-e2e`.
 */
const val DATA_DIR_PROPERTY: String = "redraft.dataDir"

private fun overriddenDirectory(): File? = System.getProperty(DATA_DIR_PROPERTY)?.takeIf { it.isNotBlank() }?.let(::File)

/** `~/Library/Application Support/Redraft` on macOS, `~/.config/redraft` elsewhere. */
private fun settingsDirectory(): File {
    overriddenDirectory()?.let { return it }
    val home = File(System.getProperty("user.home"))
    return if (isMacOs()) {
        File(home, "Library/Application Support/Redraft")
    } else {
        File(home, ".config/redraft")
    }
}

/**
 * Where user data such as history lives: `~/Library/Application Support/Redraft` on macOS (next to the
 * settings), and `$XDG_DATA_HOME/redraft` (default `~/.local/share/redraft`) elsewhere. Not the temp
 * directory, which the OS may clear.
 */
private fun dataDirectory(): File {
    overriddenDirectory()?.let { return it }
    if (isMacOs()) return settingsDirectory()
    val xdgDataHome = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
    val base = xdgDataHome?.let(::File) ?: File(System.getProperty("user.home"), ".local/share")
    return File(base, "redraft")
}
