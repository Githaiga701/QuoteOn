package app.marginalia.reader.domain

import app.marginalia.reader.domain.model.Author
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.Work
import java.text.Normalizer

data class SearchResults(
    val quotes: List<Quote> = emptyList(),
    val authors: List<Author> = emptyList(),
    val works: List<Work> = emptyList(),
    val tags: List<Tag> = emptyList(),
) {
    val isEmpty: Boolean get() = quotes.isEmpty() && authors.isEmpty() && works.isEmpty() && tags.isEmpty()
}

/** Accent- and punctuation-insensitive search. Every word of the query must match some field. */
object CatalogSearch {
    private val marks = Regex("\\p{M}+")
    private val apostrophes = Regex("['’]")
    private val nonWord = Regex("[^\\p{L}\\p{N}\\s]")
    private val spaces = Regex("\\s+")

    /** "Brontë's world" -> "brontes world": accents and apostrophes dropped, other punctuation becomes space. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(marks, "")
            .replace(apostrophes, "")
            .lowercase()
            .replace(nonWord, " ")
            .replace(spaces, " ")
            .trim()

    fun matches(query: String, fields: List<String?>): Boolean {
        val terms = normalize(query).split(' ').filter { it.isNotBlank() }
        if (terms.isEmpty()) return true
        val haystack = fields.filterNotNull().map(::normalize)
        return terms.all { term -> haystack.any { it.contains(term) } }
    }

    fun quoteFields(q: Quote): List<String?> =
        listOf(q.text, q.author.displayName, q.work?.title, q.poemTitle) + q.tags.map { it.name }

    fun search(catalog: Catalog, query: String): SearchResults {
        if (normalize(query).isBlank()) return SearchResults()
        return SearchResults(
            quotes = catalog.quotes.filter { matches(query, quoteFields(it)) },
            authors = catalog.authors.filter { matches(query, listOf(it.displayName, it.sortName)) },
            works = catalog.works.filter { matches(query, listOf(it.title)) },
            tags = (catalog.themes + catalog.moods).filter { matches(query, listOf(it.name)) },
        )
    }
}
