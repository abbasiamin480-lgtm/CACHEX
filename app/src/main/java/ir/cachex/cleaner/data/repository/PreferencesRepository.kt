package ir.cachex.cleaner.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ir.cachex.cleaner.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cacheXDataStore: DataStore<Preferences> by preferencesDataStore(name = "cachex_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val WHITELISTED_PACKAGES = stringSetPreferencesKey("whitelisted_packages")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val whitelistedPackages: Flow<Set<String>> = context.cacheXDataStore.data.map { prefs ->
        prefs[Keys.WHITELISTED_PACKAGES] ?: emptySet()
    }

    val themeMode: Flow<ThemeMode> = context.cacheXDataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    suspend fun toggleWhitelist(packageName: String) {
        context.cacheXDataStore.edit { prefs ->
            val current = prefs[Keys.WHITELISTED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(packageName)) {
                current.remove(packageName)
            } else {
                current.add(packageName)
            }
            prefs[Keys.WHITELISTED_PACKAGES] = current
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cacheXDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
