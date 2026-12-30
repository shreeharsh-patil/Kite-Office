package com.kiteoffice.app

import android.app.Application
import android.content.ComponentCallbacks2
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.data.KiteDatabase
import com.kiteoffice.core.storage.MemoryTrimRegistry
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.feature.home.KitePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KiteApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: KiteDatabase
        private set

    lateinit var store: WorkspaceStore
        private set

    lateinit var repository: DocumentRepository
        private set

    lateinit var preferences: KitePreferences
        private set

    override fun onCreate() {
        super.onCreate()
        database = KiteDatabase.create(this)
        repository = DocumentRepository(database.documents())
        store = WorkspaceStore(this)
        preferences = KitePreferences(this)

        appScope.launch {
            runCatching { store.cleanupStaleTemps() }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        MemoryTrimRegistry.dispatch(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            appScope.launch {
                runCatching { store.cleanupStaleTemps(maxAgeMs = 10 * 60_000L) }
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        MemoryTrimRegistry.dispatch(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        appScope.launch {
            runCatching {
                store.clearExportCache()
                store.cleanupStaleTemps(maxAgeMs = 0L)
            }
        }
    }

    companion object {
        /** Allows PDF/office engines or UI layers to register bounded cache eviction hooks. */
        fun registerMemoryTrimListener(listener: (Int) -> Unit): () -> Unit =
            MemoryTrimRegistry.register(listener)
    }
}
