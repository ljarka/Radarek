package com.github.ljarka.radarek.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Photos of places, from the sites that own them, kept only in memory. Small enough to need no image library. Those sites
 * see the address of the phone and nothing else.
 */
@Singleton
class StayPhotos @Inject constructor(private val client: OkHttpClient) {
    private val kept = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / MEMORY_SHARE).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val few = Semaphore(PARALLEL)

    fun ready(url: String): Bitmap? = kept.get(url)

    /** Null when it cannot be fetched; the card then does without it. */
    suspend fun load(url: String): Bitmap? = ready(url) ?: few.withPermit {
        withContext(Dispatchers.IO) {
            try {
                download(url)?.also { kept.put(url, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                null
            }
        }
    }

    private fun download(url: String): Bitmap? {
        val address = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return null
        val bytes = client.newCall(Request.Builder().url(address).build()).execute().use { response ->
            if (!response.isSuccessful || response.body.contentLength() > MAX_BYTES) return null
            val source = response.body.source()
            if (source.request(MAX_BYTES + 1)) return null
            source.buffer.readByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var smaller = 1
        while (bounds.outWidth / (smaller * 2) >= WIDTH) smaller *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = smaller },
        )
    }

    private companion object {
        const val MEMORY_SHARE = 8
        const val PARALLEL = 4
        const val MAX_BYTES = 8_000_000L
        const val WIDTH = 700
    }
}
