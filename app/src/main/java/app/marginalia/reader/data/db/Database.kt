package app.marginalia.reader.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The reader's private state for one quote. Rows exist only once the reader has interacted. */
@Entity(tableName = "quote_state")
data class QuoteStateEntity(
    @PrimaryKey val quoteId: String,
    val liked: Boolean = false,
    val saved: Boolean = false,
    val savedAt: Long? = null,
    val lessLikeThis: Boolean = false,
)

/** Reading history, used only to avoid repeats. Trimmed to a fixed size; cleared on request. */
@Entity(tableName = "view_history", indices = [Index("viewedAt")])
data class ViewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quoteId: String,
    val viewedAt: Long,
)

/** Correction reports, held on the device until a reporting endpoint exists. */
@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quoteId: String,
    val issueType: String,
    val details: String,
    val sourceReference: String,
    val createdAt: Long,
)

@Dao
interface QuoteStateDao {
    @Query("SELECT * FROM quote_state")
    fun observeAll(): Flow<List<QuoteStateEntity>>

    @Query("SELECT * FROM quote_state WHERE quoteId = :quoteId")
    suspend fun get(quoteId: String): QuoteStateEntity?

    @Upsert
    suspend fun upsert(state: QuoteStateEntity)

    @Query("UPDATE quote_state SET liked = 0, lessLikeThis = 0")
    suspend fun clearSignals()

    @Query("DELETE FROM quote_state WHERE liked = 0 AND saved = 0 AND lessLikeThis = 0")
    suspend fun deleteEmpty()
}

@Dao
interface ViewDao {
    @Insert
    suspend fun insert(view: ViewEntity)

    @Query("SELECT quoteId FROM view_history ORDER BY viewedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<String>

    @Query("DELETE FROM view_history WHERE id NOT IN (SELECT id FROM view_history ORDER BY viewedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM view_history")
    suspend fun clear()
}

@Dao
interface ReportDao {
    @Insert
    suspend fun insert(report: ReportEntity)
}

@Database(
    entities = [QuoteStateEntity::class, ViewEntity::class, ReportEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class MarginaliaDatabase : RoomDatabase() {
    abstract fun quoteStateDao(): QuoteStateDao
    abstract fun viewDao(): ViewDao
    abstract fun reportDao(): ReportDao
}
