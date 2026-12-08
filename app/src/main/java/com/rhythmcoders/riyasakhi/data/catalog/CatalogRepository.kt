package com.rhythmcoders.riyasakhi.data.catalog

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Loads assets/catalog.json lazily, off the main thread, and caches it. */
class CatalogRepository(private val context: Context) {
    private val mutex = Mutex()

    @Volatile
    private var cached: Catalog? = null

    suspend fun get(): Catalog {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: withContext(Dispatchers.IO) {
                val text = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
                parse(text)
            }.also { cached = it }
        }
    }

    companion object {
        const val ASSET_NAME = "catalog.json"

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): Catalog = json.decodeFromString(Catalog.serializer(), text)
    }
}
