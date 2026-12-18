package app.marginalia.reader.data

import androidx.room.withTransaction
import app.marginalia.reader.data.db.MarginaliaDatabase
import app.marginalia.reader.data.db.QuoteStateEntity
import app.marginalia.reader.data.db.ReportEntity
import app.marginalia.reader.data.db.ViewEntity
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.model.QuoteState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Saves, likes, "less like this", reading history and reports. All stored only on the device. */
class LibraryRepository(
    private val db: MarginaliaDatabase,
    private val preferences: PreferencesRepository,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val states = db.quoteStateDao()
    private val views = db.viewDao()
    private val reports = db.reportDao()

    val quoteStates: Flow<Map<String, QuoteState>> = states.observeAll().map { rows ->
        rows.associate { it.quoteId to QuoteState(it.quoteId, it.liked, it.saved, it.savedAt, it.lessLikeThis) }
    }

    suspend fun toggleLike(quoteId: String) = mutate(quoteId) { it.copy(liked = !it.liked) }

    suspend fun toggleSave(quoteId: String) = mutate(quoteId) {
        if (it.saved) it.copy(saved = false, savedAt = null) else it.copy(saved = true, savedAt = clock())
    }

    suspend fun setLessLikeThis(quoteId: String, value: Boolean) = mutate(quoteId) { it.copy(lessLikeThis = value) }

    suspend fun recordView(quoteId: String) {
        if (!preferences.preferences.first().historyEnabled) return
        views.insert(ViewEntity(quoteId = quoteId, viewedAt = clock()))
        views.trim(HISTORY_LIMIT)
    }

    suspend fun recentViews(limit: Int = 50): List<String> = views.recent(limit)

    suspend fun clearHistory() = views.clear()

    /** Clears likes, "less like this" and history. Saved quotes are kept. */
    suspend fun resetRecommendations() = db.withTransaction {
        states.clearSignals()
        states.deleteEmpty()
        views.clear()
    }

    suspend fun submitReport(quoteId: String, issueType: String, details: String, sourceReference: String) {
        reports.insert(ReportEntity(quoteId = quoteId, issueType = issueType, details = details, sourceReference = sourceReference, createdAt = clock()))
    }

    private suspend fun mutate(quoteId: String, change: (QuoteStateEntity) -> QuoteStateEntity) {
        db.withTransaction {
            states.upsert(change(states.get(quoteId) ?: QuoteStateEntity(quoteId)))
        }
    }

    private companion object {
        const val HISTORY_LIMIT = 500
    }
}
