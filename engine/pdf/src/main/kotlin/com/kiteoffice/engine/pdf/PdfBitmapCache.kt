package com.kiteoffice.engine.pdf

import android.graphics.Bitmap
import android.util.LruCache
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

data class PdfCacheStats(
    val sizeBytes: Int,
    val maxBytes: Int,
    val hitCount: Int,
    val missCount: Int,
)

/**
 * Global weak-reference registry so Application.onTrimMemory can evict every active PDF bitmap cache
 * without coupling :app to individual editor screen instances.
 */
object PdfMemoryRegistry {
    private val caches = CopyOnWriteArrayList<WeakReference<PdfBitmapCache>>()

    fun register(cache: PdfBitmapCache) {
        prune()
        caches.add(WeakReference(cache))
    }

    fun unregister(cache: PdfBitmapCache) {
        caches.removeAll { it.get() == null || it.get() === cache }
    }

    fun trimMemory(level: Int) {
        val iterator = caches.iterator()
        while (iterator.hasNext()) {
            val ref = iterator.next()
            val cache = ref.get()
            if (cache == null) {
                caches.remove(ref)
            } else {
                cache.trimMemory(level)
            }
        }
    }

    private fun prune() {
        caches.removeAll { it.get() == null }
    }
}

/**
 * Bounded, byte-aware LRU cache for rendered PDF page bitmaps.
 * Never recycles bitmaps on eviction because Compose UI frames may still reference them briefly;
 * evicted bitmaps are reclaimed safely by GC once unreferenced.
 */
class PdfBitmapCache(
    val maxBytes: Int = PdfCacheBudget.computeMaxBytes(Runtime.getRuntime().maxMemory()),
) {
    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeUnless { it.isRecycled }

    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        if (bitmap.allocationByteCount <= maxBytes) {
            cache.put(key, bitmap)
        }
    }

    fun evictDocument(docKey: String) {
        val prefix = "$docKey#"
        val snapshot = cache.snapshot()
        for (key in snapshot.keys) {
            if (key.startsWith(prefix)) {
                cache.remove(key)
            }
        }
    }

    fun trimMemory(level: Int) {
        val target = PdfCacheBudget.trimTargetBytes(maxBytes, level) ?: return
        if (target <= 0) {
            cache.evictAll()
        } else {
            cache.trimToSize(target)
        }
    }

    fun evictAll() {
        cache.evictAll()
    }

    fun stats(): PdfCacheStats = PdfCacheStats(
        sizeBytes = cache.size(),
        maxBytes = maxBytes,
        hitCount = cache.hitCount(),
        missCount = cache.missCount(),
    )
}
