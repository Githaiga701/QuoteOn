package app.marginalia.reader.domain.model

enum class ContentType { PROSE_QUOTE, POETRY_EXCERPT }

/** How confident the catalog is that these words belong to this author. Always shown with text, never colour alone. */
enum class AttributionStatus(val label: String, val explanation: String) {
    VERIFIED(
        "Verified source",
        "These words have been checked against the cited source.",
    ),
    ATTRIBUTED_UNVERIFIED(
        "Attributed, not verified",
        "Widely attributed to this author, but the exact wording hasn't yet been confirmed against a primary source.",
    ),
    DISPUTED(
        "Disputed attribution",
        "No reliable source shows this author wrote or said these words. It's included so the record is clear, not as a genuine quotation.",
    ),
    EDITORIAL_PARAPHRASE(
        "Editorial paraphrase",
        "A paraphrase written by our editors. These are not the author's own words.",
    ),
}

enum class TagKind { THEME, MOOD }

data class Tag(val id: String, val name: String, val description: String, val kind: TagKind)

data class Author(
    val id: String,
    val displayName: String,
    val sortName: String,
    val bio: String,
    val birthYear: Int?,
    val deathYear: Int?,
    val notes: String?,
)

data class Work(
    val id: String,
    val title: String,
    val authorId: String,
    val publicationYear: Int?,
    val edition: String?,
    val publisher: String?,
    val translator: String?,
    val citationDetails: String?,
    val rightsStatus: String,
    val licenseReference: String,
)

data class Quote(
    val id: String,
    val text: String,
    val contentType: ContentType,
    val author: Author,
    val work: Work?,
    val language: String,
    val translator: String?,
    val poemTitle: String?,
    val excerptContext: String?,
    val themes: List<Tag>,
    val moods: List<Tag>,
    val intensity: Int,
    val attributionStatus: AttributionStatus,
    val sourceCitation: String,
    val sourceUrl: String?,
    val rightsStatus: String,
    val licenseReference: String,
    val editorialNote: String?,
    val reviewedAt: String?,
) {
    val tags: List<Tag> get() = themes + moods
}

data class CuratedCollection(
    val id: String,
    val title: String,
    val description: String,
    val curator: String,
    val quoteIds: List<String>,
)

/** The reader's private relationship with one quote. */
data class QuoteState(
    val quoteId: String,
    val liked: Boolean = false,
    val saved: Boolean = false,
    val savedAt: Long? = null,
    val lessLikeThis: Boolean = false,
)

class Catalog(
    val authors: List<Author>,
    val works: List<Work>,
    val quotes: List<Quote>,
    val themes: List<Tag>,
    val moods: List<Tag>,
    val collections: List<CuratedCollection>,
) {
    val quotesById: Map<String, Quote> = quotes.associateBy { it.id }
    val authorsById: Map<String, Author> = authors.associateBy { it.id }
    val worksById: Map<String, Work> = works.associateBy { it.id }
    val tagsById: Map<String, Tag> = (themes + moods).associateBy { it.id }
    val collectionsById: Map<String, CuratedCollection> = collections.associateBy { it.id }

    fun quotesByAuthor(authorId: String): List<Quote> = quotes.filter { it.author.id == authorId }

    fun quotesWithTag(tagId: String): List<Quote> = quotes.filter { q -> q.tags.any { it.id == tagId } }

    fun worksByAuthor(authorId: String): List<Work> = works.filter { it.authorId == authorId }
}

/** Rights values a quote may carry and still be published in the app. */
object RightsStatus {
    const val PUBLIC_DOMAIN = "public_domain"
    const val PUBLIC_DOMAIN_US = "public_domain_us"
    const val LICENSED = "licensed"
    const val PERMISSION_GRANTED = "permission_granted"

    val publishable = setOf(PUBLIC_DOMAIN, PUBLIC_DOMAIN_US, LICENSED, PERMISSION_GRANTED)

    fun label(status: String): String = when (status) {
        PUBLIC_DOMAIN -> "Public domain"
        PUBLIC_DOMAIN_US -> "Public domain in the United States"
        LICENSED -> "Used under licence"
        PERMISSION_GRANTED -> "Used with permission"
        else -> "Rights not confirmed"
    }
}
