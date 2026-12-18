package app.marginalia.reader

import app.marginalia.reader.TestData.catalog
import app.marginalia.reader.TestData.hope
import app.marginalia.reader.TestData.nature
import app.marginalia.reader.TestData.quote
import app.marginalia.reader.TestData.reflective
import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Intensity
import app.marginalia.reader.domain.model.UserPreferences
import app.marginalia.reader.domain.recommend.FeedRanker
import app.marginalia.reader.domain.recommend.FeedSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRankerTest {
    private val prefs = UserPreferences()

    private fun ids(signals: FeedSignals, vararg seeds: Long = longArrayOf(1, 2, 3, 42, 99)) =
        seeds.map { seed -> FeedRanker.rank(sample, signals, seed).map { it.quote.id } }

    private val sample = catalog(
        quote("a1", "alice", themes = listOf(hope)),
        quote("a2", "alice", themes = listOf(nature)),
        quote("b1", "bob", themes = listOf(hope), moods = listOf(reflective)),
        quote("c1", "carol", themes = listOf(nature)),
    )

    @Test
    fun followedAuthorRanksFirstAndExplainsWhy() {
        val c = catalog(quote("a1", "alice"), quote("b1", "bob"), quote("c1", "carol"))
        repeat(20) { seed ->
            val result = FeedRanker.rank(c, FeedSignals(prefs.copy(followedAuthors = setOf("bob"))), seed.toLong())
            assertEquals("b1", result.first().quote.id)
            assertTrue(result.first().reasons.any { "You follow Bob" in it })
        }
    }

    @Test
    fun followedThemeOutranksUnrelatedQuotes() {
        val c = catalog(quote("a1", "alice"), quote("b1", "bob", themes = listOf(hope)), quote("c1", "carol"))
        val result = FeedRanker.rank(c, FeedSignals(prefs.copy(followedThemes = setOf("hope"))), 7)
        assertEquals("b1", result.first().quote.id)
        assertTrue(result.first().reasons.any { "hope" in it })
    }

    @Test
    fun lessLikeThisRemovesTheQuoteAndDemotesItsAuthor() {
        val c = catalog(quote("a1", "alice"), quote("a2", "alice"), quote("b1", "bob"), quote("c1", "carol"))
        repeat(20) { seed ->
            val result = FeedRanker.rank(c, FeedSignals(prefs, lessLikeThis = setOf("a1")), seed.toLong())
            assertFalse(result.any { it.quote.id == "a1" })
            assertEquals("a2", result.last().quote.id)
        }
    }

    @Test
    fun disputedQuotesAreHiddenUnlessOptedIn() {
        val c = catalog(quote("a1", "alice"), quote("d1", "dan", status = AttributionStatus.DISPUTED))
        assertFalse(FeedRanker.rank(c, FeedSignals(prefs), 1).any { it.quote.id == "d1" })
        assertTrue(FeedRanker.rank(c, FeedSignals(prefs.copy(showDisputed = true)), 1).any { it.quote.id == "d1" })
    }

    @Test
    fun editorialParaphrasesNeverAppearInTheFeed() {
        val c = catalog(quote("a1", "alice"), quote("p1", "pat", status = AttributionStatus.EDITORIAL_PARAPHRASE))
        assertFalse(FeedRanker.rank(c, FeedSignals(prefs.copy(showDisputed = true)), 1).any { it.quote.id == "p1" })
    }

    @Test
    fun hiddenAuthorsAndThemesAreExcluded() {
        val hidden = prefs.copy(hiddenAuthors = setOf("bob"), hiddenThemes = setOf("nature"))
        ids(FeedSignals(hidden)).forEach { order -> assertEquals(listOf("a1"), order) }
    }

    @Test
    fun hiddenAuthorStaysHiddenEvenWhenFollowed() {
        val p = prefs.copy(followedAuthors = setOf("bob"), hiddenAuthors = setOf("bob"))
        assertFalse(FeedRanker.rank(sample, FeedSignals(p), 1).any { it.quote.author.id == "bob" })
    }

    @Test
    fun avoidsBackToBackQuotesFromTheSameAuthor() {
        val c = catalog(
            quote("a1", "alice"), quote("a2", "alice"), quote("a3", "alice"),
            quote("b1", "bob"), quote("b2", "bob"), quote("b3", "bob"),
        )
        repeat(20) { seed ->
            val authors = FeedRanker.rank(c, FeedSignals(prefs), seed.toLong()).map { it.quote.author.id }
            assertTrue("seed $seed gave $authors", authors.zipWithNext().none { (x, y) -> x == y })
        }
    }

    @Test
    fun recentlySeenQuotesArePushedDown() {
        val c = catalog(quote("a1", "alice"), quote("b1", "bob"), quote("c1", "carol"))
        repeat(20) { seed ->
            val result = FeedRanker.rank(c, FeedSignals(prefs, recentlySeen = listOf("a1")), seed.toLong())
            assertEquals("a1", result.last().quote.id)
        }
    }

    @Test
    fun savesTeachTheFeedAboutAuthors() {
        val c = catalog(quote("a1", "alice"), quote("a2", "alice"), quote("b1", "bob"), quote("c1", "carol"))
        repeat(20) { seed ->
            val result = FeedRanker.rank(c, FeedSignals(prefs, saved = setOf("a1")), seed.toLong())
            assertEquals("a2", result.first().quote.id)
            assertTrue(result.first().reasons.any { "other lines by Alice" in it })
        }
    }

    @Test
    fun lighterIntensityDemotesChallengingQuotes() {
        val c = catalog(quote("heavy", "alice", intensity = 3), quote("light", "bob", intensity = 1))
        repeat(20) { seed ->
            val result = FeedRanker.rank(c, FeedSignals(prefs.copy(intensity = Intensity.LIGHTER)), seed.toLong())
            assertEquals("light", result.first().quote.id)
        }
    }

    @Test
    fun personalizationOffIgnoresSignalsButKeepsFilters() {
        val p = prefs.copy(personalizationEnabled = false, followedAuthors = setOf("bob"), hiddenAuthors = setOf("carol"))
        val result = FeedRanker.rank(sample, FeedSignals(p), 3)
        assertEquals(setOf("a1", "a2", "b1"), result.map { it.quote.id }.toSet())
        assertTrue(result.all { it.reasons == listOf(FeedRanker.REASON_UNPERSONALIZED) })
    }

    @Test
    fun followingModeShowsOnlyFollowedAuthorsAndThemes() {
        val p = prefs.copy(followedAuthors = setOf("carol"), followedThemes = setOf("hope"))
        val result = FeedRanker.rank(sample, FeedSignals(p), 1, followingOnly = true)
        assertEquals(setOf("a1", "b1", "c1"), result.map { it.quote.id }.toSet())
    }

    @Test
    fun coldStartStillProducesAFullFeedWithStarterReasons() {
        val result = FeedRanker.rank(sample, FeedSignals(prefs), 5)
        assertEquals(4, result.size)
        assertTrue(result.all { it.reasons.isNotEmpty() })
    }

    @Test
    fun explorationSlotsAppearInLongerFeeds() {
        val quotes = (1..20).map { quote("q$it", "author${it % 7}", themes = if (it % 2 == 0) listOf(hope) else emptyList()) }
        val c = catalog(*quotes.toTypedArray())
        val result = FeedRanker.rank(c, FeedSignals(prefs.copy(followedThemes = setOf("hope"))), 11)
        assertEquals(20, result.size)
        assertTrue(result.any { it.exploratory && it.reasons == listOf(FeedRanker.REASON_EXPLORE) })
    }
}
