package app.marginalia.reader

import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Author
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.ContentType
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.TagKind

object TestData {
    val hope = Tag("hope", "Hope", "", TagKind.THEME)
    val nature = Tag("nature", "Nature", "", TagKind.THEME)
    val reflective = Tag("reflective", "Reflective", "", TagKind.MOOD)

    fun author(id: String) = Author(id, id.replaceFirstChar { it.uppercase() }, id, "", null, null, null)

    fun quote(
        id: String,
        authorId: String,
        themes: List<Tag> = emptyList(),
        moods: List<Tag> = emptyList(),
        status: AttributionStatus = AttributionStatus.VERIFIED,
        intensity: Int = 2,
    ) = Quote(
        id = id,
        text = "Text of $id",
        contentType = ContentType.PROSE_QUOTE,
        author = author(authorId),
        work = null,
        language = "en",
        translator = null,
        poemTitle = null,
        excerptContext = null,
        themes = themes,
        moods = moods,
        intensity = intensity,
        attributionStatus = status,
        sourceCitation = "Citation for $id",
        sourceUrl = null,
        rightsStatus = "public_domain",
        licenseReference = "test",
        editorialNote = null,
        reviewedAt = null,
    )

    fun catalog(vararg quotes: Quote) = Catalog(
        authors = quotes.map { it.author }.distinctBy { it.id },
        works = emptyList(),
        quotes = quotes.toList(),
        themes = listOf(hope, nature),
        moods = listOf(reflective),
        collections = emptyList(),
    )
}
