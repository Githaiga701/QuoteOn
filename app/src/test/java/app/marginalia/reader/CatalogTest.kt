package app.marginalia.reader

import app.marginalia.reader.data.catalog.CatalogParser
import app.marginalia.reader.domain.CatalogSearch
import app.marginalia.reader.domain.QuoteFormatter
import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.RightsStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Launch-checklist rules (blueprint section 15), run against the catalog that actually ships. */
class CatalogTest {
    private val result = CatalogParser.parse(File("src/main/assets/catalog.json").readText())
    private val catalog = result.catalog

    @Test
    fun bundledCatalogHasNoProblems() {
        assertEquals(emptyList<String>(), result.problems)
        assertTrue(catalog.quotes.size >= 20)
    }

    @Test
    fun everyQuoteHasCitationRightsAndStatus() {
        catalog.quotes.forEach { q ->
            assertTrue("${q.id} citation", q.sourceCitation.isNotBlank())
            assertTrue("${q.id} rights", q.rightsStatus in RightsStatus.publishable)
            assertTrue("${q.id} licence", q.licenseReference.isNotBlank())
            assertTrue("${q.id} themes", q.themes.isNotEmpty())
        }
    }

    @Test
    fun verifiedQuotesNameAWorkByTheSameAuthor() {
        catalog.quotes.filter { it.attributionStatus == AttributionStatus.VERIFIED }.forEach { q ->
            val work = assertNotNullAndGet(q.work, q.id)
            assertEquals(q.author.id, work.authorId)
        }
    }

    @Test
    fun uncertainQuotesExplainThemselves() {
        catalog.quotes.filter { it.attributionStatus != AttributionStatus.VERIFIED }.forEach { q ->
            assertFalse("${q.id} needs an editorial note", q.editorialNote.isNullOrBlank())
        }
    }

    @Test
    fun translationsNameTheTranslator() {
        catalog.quotes.filter { it.work?.translator != null }.forEach { q ->
            assertEquals(q.id, q.work?.translator, q.translator)
        }
    }

    @Test
    fun parserRejectsUnpublishableItems() {
        val bad = """
            {"catalog_version":1,"themes":[{"id":"t","name":"T","description":""}],"moods":[],
             "authors":[{"id":"a","display_name":"A","sort_name":"A","bio":""}],"works":[],
             "quotes":[
               {"id":"no-rights","text":"x","content_type":"prose_quote","author_id":"a","language":"en","themes":["t"],
                "attribution_status":"attributed_unverified","source_citation":"c","rights_status":"unknown","license_reference":"r"},
               {"id":"no-work","text":"x","content_type":"prose_quote","author_id":"a","language":"en","themes":["t"],
                "attribution_status":"verified","source_citation":"c","rights_status":"public_domain","license_reference":"r"},
               {"id":"silent-dispute","text":"x","content_type":"prose_quote","author_id":"a","language":"en","themes":["t"],
                "attribution_status":"disputed","source_citation":"c","rights_status":"public_domain","license_reference":"r"}
             ]}
        """.trimIndent()
        val parsed = CatalogParser.parse(bad)
        assertTrue(parsed.catalog.quotes.isEmpty())
        assertEquals(3, parsed.problems.size)
    }

    @Test
    fun searchIgnoresAccentsCaseAndPunctuation() {
        val results = CatalogSearch.search(catalog, "BRONTE")
        assertTrue(results.authors.any { it.id == "c-bronte" })
        assertTrue(CatalogSearch.search(catalog, "worlds stage").quotes.any { it.id == "ayli-stage" })
        assertTrue(CatalogSearch.search(catalog, "zzqqxx").isEmpty)
    }

    @Test
    fun shareTextKeepsAttributionAndUncertaintyLabels() {
        val verified = catalog.quotesById.getValue("austen-truth")
        val text = QuoteFormatter.shareText(verified)
        assertTrue(text.contains("Jane Austen"))
        assertTrue(text.contains("Pride and Prejudice"))
        assertTrue(text.contains("Source: "))
        assertFalse(text.contains("Note:"))

        val disputed = catalog.quotesById.getValue("gandhi-change")
        assertTrue(QuoteFormatter.shareText(disputed).contains("disputed"))

        val translated = catalog.quotesById.getValue("dostoevsky-sick")
        assertTrue(QuoteFormatter.shareText(translated).contains("trans. Constance Garnett"))
    }

    private fun <T : Any> assertNotNullAndGet(value: T?, label: String): T {
        assertNotNull(label, value)
        return value!!
    }
}
