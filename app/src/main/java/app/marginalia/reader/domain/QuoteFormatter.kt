package app.marginalia.reader.domain

import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Author
import app.marginalia.reader.domain.model.Quote

/** Text formatting that keeps attribution attached to the words wherever they go. */
object QuoteFormatter {

    /** e.g. "“Hope”, Poems by Emily Dickinson, Second Series (1891)" or "Notes from Underground (1918), trans. Constance Garnett". */
    fun sourceLabel(quote: Quote): String? {
        val work = quote.work
        val parts = mutableListOf<String>()
        val poem = quote.poemTitle
        if (poem != null && poem != work?.title) parts += "“$poem”"
        if (work != null) parts += work.title + (work.publicationYear?.let { " ($it)" } ?: "")
        val label = parts.joinToString(", ")
        val translator = quote.translator ?: work?.translator
        return when {
            label.isEmpty() -> null
            translator != null -> "$label, trans. $translator"
            else -> label
        }
    }

    fun lifeDates(author: Author): String? = when {
        author.birthYear != null && author.deathYear != null -> "${author.birthYear}–${author.deathYear}"
        author.deathYear != null -> "died ${author.deathYear}"
        author.birthYear != null -> "born ${author.birthYear}"
        else -> null
    }

    fun statusNotice(status: AttributionStatus): String? = when (status) {
        AttributionStatus.VERIFIED -> null
        AttributionStatus.ATTRIBUTED_UNVERIFIED -> "Note: attributed, but the wording is not yet verified."
        AttributionStatus.DISPUTED -> "Note: this attribution is disputed. No reliable source has been found."
        AttributionStatus.EDITORIAL_PARAPHRASE -> "Note: editorial paraphrase, not the author's own words."
    }

    /** Plain-text share and copy format. Uncertain items always carry their label. */
    fun shareText(quote: Quote): String = buildString {
        append('“').append(quote.text).append('”').append('\n')
        append("— ").append(quote.author.displayName)
        sourceLabel(quote)?.let { append(", ").append(it) }
        statusNotice(quote.attributionStatus)?.let { append("\n").append(it) }
        append("\nSource: ").append(quote.sourceCitation)
    }
}
