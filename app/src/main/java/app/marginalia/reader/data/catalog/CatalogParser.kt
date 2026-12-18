package app.marginalia.reader.data.catalog

import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Author
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.ContentType
import app.marginalia.reader.domain.model.CuratedCollection
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.RightsStatus
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.TagKind
import app.marginalia.reader.domain.model.Work
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

data class CatalogParseResult(val catalog: Catalog, val problems: List<String>)

/**
 * Parses the catalog JSON (snake_case, matching the blueprint's data model) and enforces the
 * publication rules: an item without a citation, a known author, or a publishable rights status
 * is dropped and reported, never shown.
 */
object CatalogParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): CatalogParseResult {
        val dto = json.decodeFromString<CatalogDto>(text)
        val problems = mutableListOf<String>()

        val themes = dto.themes.map { Tag(it.id, it.name, it.description, TagKind.THEME) }
        val moods = dto.moods.map { Tag(it.id, it.name, it.description, TagKind.MOOD) }
        duplicates((themes + moods).map { it.id }).forEach { problems += "Duplicate theme/mood id: $it" }
        val tags = (themes + moods).associateBy { it.id }

        val authors = dto.authors.map {
            Author(it.id, it.displayName, it.sortName, it.bio, it.birthYear, it.deathYear, it.notes)
        }
        duplicates(authors.map { it.id }).forEach { problems += "Duplicate author id: $it" }
        val authorsById = authors.associateBy { it.id }

        val works = dto.works.mapNotNull { w ->
            if (w.authorId !in authorsById) {
                problems += "Work ${w.id}: unknown author ${w.authorId}"
                return@mapNotNull null
            }
            Work(
                w.id, w.title, w.authorId, w.publicationYear, w.edition, w.publisher, w.translator,
                w.citationDetails, w.rightsStatus, w.licenseReference,
            )
        }
        duplicates(works.map { it.id }).forEach { problems += "Duplicate work id: $it" }
        val worksById = works.associateBy { it.id }

        val quotes = dto.quotes.mapNotNull { toQuote(it, authorsById, worksById, tags, problems) }
        duplicates(quotes.map { it.id }).forEach { problems += "Duplicate quote id: $it" }
        val quoteIds = quotes.map { it.id }.toSet()

        val collections = dto.collections.map { c ->
            c.quoteIds.filterNot { it in quoteIds }.forEach { problems += "Collection ${c.id}: unknown quote $it" }
            CuratedCollection(c.id, c.title, c.description, c.curator, c.quoteIds.filter { it in quoteIds })
        }

        return CatalogParseResult(Catalog(authors, works, quotes, themes, moods, collections), problems)
    }

    private fun toQuote(
        q: QuoteDto,
        authors: Map<String, Author>,
        works: Map<String, Work>,
        tags: Map<String, Tag>,
        problems: MutableList<String>,
    ): Quote? {
        fun reject(reason: String): Quote? {
            problems += "Quote ${q.id}: $reason"
            return null
        }

        val author = authors[q.authorId] ?: return reject("unknown author ${q.authorId}")
        val work = q.workId?.let { works[it] ?: return reject("unknown work $it") }
        if (work != null && work.authorId != author.id) return reject("work ${work.id} belongs to another author")
        val type = enumOrNull<ContentType>(q.contentType) ?: return reject("unknown content_type ${q.contentType}")
        val status = enumOrNull<AttributionStatus>(q.attributionStatus)
            ?: return reject("unknown attribution_status ${q.attributionStatus}")
        if (q.text.isBlank()) return reject("empty text")
        if (q.sourceCitation.isBlank()) return reject("missing source_citation")
        if (q.rightsStatus !in RightsStatus.publishable) return reject("rights_status '${q.rightsStatus}' is not publishable")
        if (q.licenseReference.isBlank()) return reject("missing license_reference")
        if (status == AttributionStatus.VERIFIED && work == null) return reject("verified quotes must name a work")
        if (status == AttributionStatus.DISPUTED && q.editorialNote.isNullOrBlank()) {
            return reject("disputed quotes must explain the dispute in editorial_note")
        }
        if (work?.translator != null && q.translator == null) return reject("work is a translation but translator is missing")

        fun resolve(ids: List<String>, kind: TagKind): List<Tag> = ids.mapNotNull { id ->
            val tag = tags[id]
            if (tag == null || tag.kind != kind) {
                problems += "Quote ${q.id}: unknown ${kind.name.lowercase()} '$id'"
                null
            } else {
                tag
            }
        }

        return Quote(
            id = q.id,
            text = q.text,
            contentType = type,
            author = author,
            work = work,
            language = q.language,
            translator = q.translator,
            poemTitle = q.poemTitle,
            excerptContext = q.excerptContext,
            themes = resolve(q.themes, TagKind.THEME),
            moods = resolve(q.moodTags, TagKind.MOOD),
            intensity = q.intensity.coerceIn(1, 3),
            attributionStatus = status,
            sourceCitation = q.sourceCitation,
            sourceUrl = q.sourceUrl,
            rightsStatus = q.rightsStatus,
            licenseReference = q.licenseReference,
            editorialNote = q.editorialNote,
            reviewedAt = q.reviewedAt,
        )
    }

    private inline fun <reified E : Enum<E>> enumOrNull(value: String): E? {
        val key = value.trim().replace(' ', '_')
        return enumValues<E>().firstOrNull { it.name.equals(key, ignoreCase = true) }
    }

    private fun duplicates(ids: List<String>): Set<String> =
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
}

@Serializable
internal data class CatalogDto(
    @SerialName("catalog_version") val catalogVersion: Int,
    @SerialName("editorial_review") val editorialReview: String? = null,
    val themes: List<TagDto>,
    val moods: List<TagDto>,
    val authors: List<AuthorDto>,
    val works: List<WorkDto>,
    val quotes: List<QuoteDto>,
    val collections: List<CollectionDto> = emptyList(),
)

@Serializable
internal data class TagDto(val id: String, val name: String, val description: String)

@Serializable
internal data class AuthorDto(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("sort_name") val sortName: String,
    val bio: String,
    @SerialName("birth_year") val birthYear: Int? = null,
    @SerialName("death_year") val deathYear: Int? = null,
    @SerialName("author_notes") val notes: String? = null,
)

@Serializable
internal data class WorkDto(
    val id: String,
    val title: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("publication_year") val publicationYear: Int? = null,
    val edition: String? = null,
    val publisher: String? = null,
    val translator: String? = null,
    @SerialName("citation_details") val citationDetails: String? = null,
    @SerialName("rights_status") val rightsStatus: String,
    @SerialName("license_reference") val licenseReference: String,
)

@Serializable
internal data class QuoteDto(
    val id: String,
    val text: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("work_id") val workId: String? = null,
    val language: String,
    val translator: String? = null,
    @SerialName("poem_title") val poemTitle: String? = null,
    @SerialName("excerpt_context") val excerptContext: String? = null,
    val themes: List<String> = emptyList(),
    @SerialName("mood_tags") val moodTags: List<String> = emptyList(),
    val intensity: Int = 2,
    @SerialName("attribution_status") val attributionStatus: String,
    @SerialName("source_citation") val sourceCitation: String,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("rights_status") val rightsStatus: String,
    @SerialName("license_reference") val licenseReference: String,
    @SerialName("editorial_note") val editorialNote: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
)

@Serializable
internal data class CollectionDto(
    val id: String,
    val title: String,
    val description: String,
    val curator: String,
    @SerialName("quote_ids") val quoteIds: List<String>,
)
