package app.marginalia.reader.data.catalog

import android.content.Context
import android.util.Log
import app.marginalia.reader.domain.model.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the reviewed catalog comes from. Today a bundled asset; later a remote API with a local cache. */
interface CatalogSource {
    suspend fun load(): Catalog
}

class AssetCatalogSource(private val context: Context) : CatalogSource {
    override suspend fun load(): Catalog = withContext(Dispatchers.IO) {
        val text = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        val result = CatalogParser.parse(text)
        result.problems.forEach { Log.w("Catalog", it) }
        result.catalog
    }
}

class CatalogRepository(private val source: CatalogSource) {
    private val mutex = Mutex()

    @Volatile
    private var cached: Catalog? = null

    suspend fun catalog(): Catalog = cached ?: mutex.withLock {
        cached ?: source.load().also { cached = it }
    }

    val catalogFlow: Flow<Catalog> = flow { emit(catalog()) }
}
