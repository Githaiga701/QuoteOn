package app.marginalia.reader.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.marginalia.reader.domain.model.Intensity
import app.marginalia.reader.domain.model.ThemeMode
import app.marginalia.reader.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.userPreferencesStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class PreferencesRepository(private val store: DataStore<Preferences>) {

    val preferences: Flow<UserPreferences> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::read)

    suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        store.edit { p -> write(p, transform(read(p))) }
    }

    private fun read(p: Preferences) = UserPreferences(
        onboardingComplete = p[ONBOARDING] ?: false,
        followedAuthors = p[FOLLOWED_AUTHORS] ?: emptySet(),
        followedThemes = p[FOLLOWED_THEMES] ?: emptySet(),
        selectedMoods = p[MOODS] ?: emptySet(),
        intensity = p[INTENSITY].toEnum(Intensity.ANY),
        personalizationEnabled = p[PERSONALIZATION] ?: true,
        historyEnabled = p[HISTORY] ?: true,
        showDisputed = p[SHOW_DISPUTED] ?: false,
        hiddenAuthors = p[HIDDEN_AUTHORS] ?: emptySet(),
        hiddenThemes = p[HIDDEN_THEMES] ?: emptySet(),
        themeMode = p[THEME_MODE].toEnum(ThemeMode.SYSTEM),
        serifQuotes = p[SERIF] ?: true,
        textScale = p[TEXT_SCALE] ?: 1f,
        recentSearches = p[RECENT_SEARCHES]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
    )

    private fun write(p: MutablePreferences, u: UserPreferences) {
        p[ONBOARDING] = u.onboardingComplete
        p[FOLLOWED_AUTHORS] = u.followedAuthors
        p[FOLLOWED_THEMES] = u.followedThemes
        p[MOODS] = u.selectedMoods
        p[INTENSITY] = u.intensity.name
        p[PERSONALIZATION] = u.personalizationEnabled
        p[HISTORY] = u.historyEnabled
        p[SHOW_DISPUTED] = u.showDisputed
        p[HIDDEN_AUTHORS] = u.hiddenAuthors
        p[HIDDEN_THEMES] = u.hiddenThemes
        p[THEME_MODE] = u.themeMode.name
        p[SERIF] = u.serifQuotes
        p[TEXT_SCALE] = u.textScale
        p[RECENT_SEARCHES] = u.recentSearches.joinToString("\n")
    }

    private companion object {
        val ONBOARDING = booleanPreferencesKey("onboarding_complete")
        val FOLLOWED_AUTHORS = stringSetPreferencesKey("followed_authors")
        val FOLLOWED_THEMES = stringSetPreferencesKey("followed_themes")
        val MOODS = stringSetPreferencesKey("selected_moods")
        val INTENSITY = stringPreferencesKey("intensity")
        val PERSONALIZATION = booleanPreferencesKey("personalization_enabled")
        val HISTORY = booleanPreferencesKey("history_enabled")
        val SHOW_DISPUTED = booleanPreferencesKey("show_disputed")
        val HIDDEN_AUTHORS = stringSetPreferencesKey("hidden_authors")
        val HIDDEN_THEMES = stringSetPreferencesKey("hidden_themes")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SERIF = booleanPreferencesKey("serif_quotes")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }
}

private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
