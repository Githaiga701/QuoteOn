package app.marginalia.reader.domain.recommend

import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Intensity
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.UserPreferences
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class FeedSignals(
    val prefs: UserPreferences,
    val liked: Set<String> = emptySet(),
    val saved: Set<String> = emptySet(),
    val lessLikeThis: Set<String> = emptySet(),
    /** Quote ids, most recently seen first. */
    val recentlySeen: List<String> = emptyList(),
)

data class RankedQuote(
    val quote: Quote,
    val score: Double,
    /** Plain-language reasons built only from the signals that actually contributed. */
    val reasons: List<String>,
    val exploratory: Boolean = false,
)

/**
 * Transparent, rules-based feed ranking (blueprint section 6).
 *
 * Every score component that can raise a quote also produces a "Why this quote?" reason, so
 * the explanation always matches the real signals. Negative signals lower scores silently.
 */
object FeedRanker {
    const val REASON_STARTER = "A starting pick from the catalog. Like or save quotes to shape what comes next."
    const val REASON_EXPLORE = "Something a little different, so your feed doesn't narrow too much."
    const val REASON_UNPERSONALIZED = "Personalization is off, so this is an even mix from the catalog."

    private const val FOLLOWED_AUTHOR = 3.0
    private const val FOLLOWED_THEME = 2.0
    private const val SELECTED_MOOD = 1.0
    private const val SAVE_WEIGHT = 1.0
    private const val LIKE_WEIGHT = 0.75
    private const val LESS_LIKE_AUTHOR = 1.5
    private const val LESS_LIKE_THEME = 0.75
    private const val LEARNED_AUTHOR_MAX = 2.5
    private const val LEARNED_THEME_MAX = 1.5
    private const val RECENT_PENALTY = 4.0
    private const val RECENT_WINDOW = 30
    private const val ALREADY_SAVED_PENALTY = 1.0
    private const val LAST_AUTHOR_PENALTY = 2.5
    private const val SECOND_LAST_AUTHOR_PENALTY = 1.0
    private const val JITTER = 0.3

    fun isEligible(quote: Quote, prefs: UserPreferences, lessLikeThis: Set<String>): Boolean = when {
        quote.id in lessLikeThis -> false
        quote.author.id in prefs.hiddenAuthors -> false
        quote.tags.any { it.id in prefs.hiddenThemes } -> false
        quote.attributionStatus == AttributionStatus.DISPUTED -> prefs.showDisputed
        quote.attributionStatus == AttributionStatus.EDITORIAL_PARAPHRASE -> false
        else -> true
    }

    fun rank(
        catalog: Catalog,
        signals: FeedSignals,
        seed: Long,
        followingOnly: Boolean = false,
        explorationEvery: Int = 5,
    ): List<RankedQuote> {
        val prefs = signals.prefs
        val random = Random(seed)
        val eligible = catalog.quotes.filter { q ->
            isEligible(q, prefs, signals.lessLikeThis) &&
                (!followingOnly || q.author.id in prefs.followedAuthors || q.themes.any { it.id in prefs.followedThemes })
        }
        if (eligible.isEmpty()) return emptyList()

        if (!prefs.personalizationEnabled) {
            val mixed = eligible.shuffled(random).map { Scored(it, 0.0, listOf(REASON_UNPERSONALIZED), disliked = false) }
            return diversify(mixed, explorationEvery = 0, random = random)
        }

        val affinity = learnAffinity(catalog, signals)
        val recent = signals.recentlySeen.distinct().take(RECENT_WINDOW)
            .withIndex().associate { (index, id) -> id to index }
        val scored = eligible.map { score(it, signals, affinity, recent, random) }
        return diversify(scored, explorationEvery, random)
    }

    internal fun intensityAdjustment(preference: Intensity, intensity: Int): Double = when (preference) {
        Intensity.ANY -> 0.0
        Intensity.LIGHTER -> when (intensity) { 1 -> 1.0; 2 -> 0.0; else -> -2.0 }
        Intensity.BALANCED -> when (intensity) { 2 -> 0.5; 3 -> -0.5; else -> 0.0 }
        Intensity.CHALLENGING -> when (intensity) { 3 -> 1.5; 2 -> 0.5; else -> -0.5 }
    }

    private class Affinity(val authors: Map<String, Double>, val themes: Map<String, Double>)

    private class Scored(val quote: Quote, val score: Double, val reasons: List<String>, val disliked: Boolean)

    private fun learnAffinity(catalog: Catalog, signals: FeedSignals): Affinity {
        val authors = HashMap<String, Double>()
        val themes = HashMap<String, Double>()
        for (id in signals.liked + signals.saved) {
            val quote = catalog.quotesById[id] ?: continue
            val weight = (if (id in signals.saved) SAVE_WEIGHT else 0.0) + (if (id in signals.liked) LIKE_WEIGHT else 0.0)
            authors[quote.author.id] = (authors[quote.author.id] ?: 0.0) + weight
            quote.themes.forEach { themes[it.id] = (themes[it.id] ?: 0.0) + weight * 0.5 }
        }
        for (id in signals.lessLikeThis) {
            val quote = catalog.quotesById[id] ?: continue
            authors[quote.author.id] = (authors[quote.author.id] ?: 0.0) - LESS_LIKE_AUTHOR
            quote.themes.forEach { themes[it.id] = (themes[it.id] ?: 0.0) - LESS_LIKE_THEME }
        }
        return Affinity(authors, themes)
    }

    private fun score(
        quote: Quote,
        signals: FeedSignals,
        affinity: Affinity,
        recent: Map<String, Int>,
        random: Random,
    ): Scored {
        val prefs = signals.prefs
        var score = 0.0
        val reasons = mutableListOf<String>()

        val followsAuthor = quote.author.id in prefs.followedAuthors
        if (followsAuthor) {
            score += FOLLOWED_AUTHOR
            reasons += "You follow ${quote.author.displayName}."
        }

        val chosenThemes = quote.themes.filter { it.id in prefs.followedThemes }
        if (chosenThemes.isNotEmpty()) {
            score += FOLLOWED_THEME * min(chosenThemes.size, 2)
            val noun = if (chosenThemes.size == 1) "theme" else "themes"
            reasons += "You chose the $noun ${names(chosenThemes)}."
        }

        val moods = quote.moods.filter { it.id in prefs.selectedMoods }
        if (moods.isNotEmpty()) {
            score += SELECTED_MOOD * min(moods.size, 2)
            reasons += "It fits the ${names(moods)} mood you picked."
        }

        val authorAffinity = affinity.authors[quote.author.id] ?: 0.0
        if (authorAffinity > 0) {
            score += min(authorAffinity, LEARNED_AUTHOR_MAX)
            if (!followsAuthor) reasons += "You liked or saved other lines by ${quote.author.displayName}."
        } else {
            score += max(authorAffinity, -LEARNED_AUTHOR_MAX)
        }

        val themeScores = quote.themes.associateWith { affinity.themes[it.id] ?: 0.0 }
        score += themeScores.values.sum().coerceIn(-LEARNED_THEME_MAX, LEARNED_THEME_MAX)
        val topLearned = themeScores.filter { it.value > 0 && it.key !in chosenThemes }.maxByOrNull { it.value }?.key
        if (topLearned != null) reasons += "You liked or saved quotes about ${topLearned.name.lowercase()}."

        score += intensityAdjustment(prefs.intensity, quote.intensity)
        recent[quote.id]?.let { index -> score -= RECENT_PENALTY * (1.0 - index.toDouble() / RECENT_WINDOW) }
        if (quote.id in signals.saved) score -= ALREADY_SAVED_PENALTY
        score += random.nextDouble() * JITTER

        return Scored(quote, score, reasons, disliked = authorAffinity < 0)
    }

    /** Greedy re-ordering that spreads authors out and reserves every Nth slot for exploration. */
    private fun diversify(scored: List<Scored>, explorationEvery: Int, random: Random): List<RankedQuote> {
        val remaining = scored.sortedByDescending { it.score }.toMutableList()
        val out = ArrayList<RankedQuote>(remaining.size)
        while (remaining.isNotEmpty()) {
            val lastAuthor = out.lastOrNull()?.quote?.author?.id
            val secondLastAuthor = out.getOrNull(out.size - 2)?.quote?.author?.id
            fun penalty(s: Scored) = when (s.quote.author.id) {
                lastAuthor -> LAST_AUTHOR_PENALTY
                secondLastAuthor -> SECOND_LAST_AUTHOR_PENALTY
                else -> 0.0
            }

            val exploreSlot = explorationEvery > 0 &&
                out.size % explorationEvery == explorationEvery - 1 &&
                remaining.size >= 4
            val explored = if (exploreSlot) {
                remaining.subList(remaining.size / 2, remaining.size)
                    .filter { !it.disliked && penalty(it) == 0.0 }
                    .randomOrNull(random)
            } else {
                null
            }
            val pick = explored ?: remaining.maxBy { it.score - penalty(it) }
            remaining.remove(pick)

            val reasons = when {
                explored != null -> listOf(REASON_EXPLORE)
                pick.reasons.isEmpty() -> listOf(REASON_STARTER)
                else -> pick.reasons
            }
            out += RankedQuote(pick.quote, pick.score, reasons, exploratory = explored != null)
        }
        return out
    }

    private fun names(tags: List<Tag>): String = tags.joinToString(" and ") { it.name.lowercase() }
}
