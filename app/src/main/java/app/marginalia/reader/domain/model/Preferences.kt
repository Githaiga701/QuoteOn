package app.marginalia.reader.domain.model

enum class Intensity(val label: String) {
    ANY("Any"),
    LIGHTER("Lighter"),
    BALANCED("Balanced"),
    CHALLENGING("Challenging"),
}

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    val followedAuthors: Set<String> = emptySet(),
    val followedThemes: Set<String> = emptySet(),
    val selectedMoods: Set<String> = emptySet(),
    val intensity: Intensity = Intensity.ANY,
    val personalizationEnabled: Boolean = true,
    val historyEnabled: Boolean = true,
    val showDisputed: Boolean = false,
    val hiddenAuthors: Set<String> = emptySet(),
    /** Hidden theme or mood ids. */
    val hiddenThemes: Set<String> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val serifQuotes: Boolean = true,
    val textScale: Float = 1f,
    val recentSearches: List<String> = emptyList(),
)

/** The preferences that affect ranking, with appearance and search history normalized away. */
fun UserPreferences.rankingInputs(): UserPreferences = copy(
    onboardingComplete = true,
    historyEnabled = true,
    themeMode = ThemeMode.SYSTEM,
    serifQuotes = true,
    textScale = 1f,
    recentSearches = emptyList(),
)

fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item
