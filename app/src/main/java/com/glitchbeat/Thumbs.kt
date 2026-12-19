package com.glitchbeat

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Small memory-bounded thumbnail cache shared by the media grid, theme cards and clip timeline. */
object Thumbs {
    private const val CACHE_KB = 12 * 1024
    private const val PREVIEW_HEIGHT = 180

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height * 4L / 1024L).toInt().coerceAtLeast(1)
    }
    private val pending = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    private suspend fun cached(key: String, loader: suspend () -> ImageBitmap?): ImageBitmap? {
        cache.get(key)?.let { return it }
        val mine = CompletableDeferred<ImageBitmap?>()
        val existing = pending.putIfAbsent(key, mine)
        if (existing != null) return existing.await()
        try {
            val loaded = loader()
            if (loaded != null) cache.put(key, loaded)
            mine.complete(loaded)
            return loaded
        } catch (e: Exception) {
            mine.complete(null)
            throw e
        } finally {
            pending.remove(key, mine)
        }
    }

    suspend fun poster(ctx: Context, uri: Uri): ImageBitmap? {
        val key = "$uri#poster"
        cache.get(key)?.let { return it }
        if (Build.VERSION.SDK_INT >= 29) {
            return cached(key) {
                withContext(Dispatchers.IO) {
                    try { ctx.contentResolver.loadThumbnail(uri, android.util.Size(256, 256), null)?.asImageBitmap() }
                    catch (_: Exception) { null }
                }
            } ?: get(ctx, uri, 0)
        }
        return get(ctx, uri, 0)
    }

    suspend fun get(ctx: Context, uri: Uri, ms: Long): ImageBitmap? {
        val key = "$uri#${ms / 500}"
        cache.get(key)?.let { return it }
        return cached(key) {
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(ctx, uri)
                    val frame = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 360
                        val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 640
                        val targetWidth = (sourceWidth * PREVIEW_HEIGHT.toFloat() / sourceHeight.coerceAtLeast(1))
                            .toInt().coerceIn(1, 360)
                        retriever.getScaledFrameAtTime(ms * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetWidth, PREVIEW_HEIGHT)
                    } else retriever.getFrameAtTime(ms * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                        ?: return@withContext null

                    val scaled = if (frame.height > PREVIEW_HEIGHT) {
                        val width = (frame.width * PREVIEW_HEIGHT.toFloat() / frame.height).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(frame, width, PREVIEW_HEIGHT, true)
                    } else frame

                    try {
                        // ImageBitmap keeps the backing Bitmap alive, so hand it an owned copy.
                        val owned = scaled.copy(Bitmap.Config.ARGB_8888, false) ?: return@withContext null
                        owned.asImageBitmap()
                    } finally {
                        if (scaled !== frame) scaled.recycle()
                        frame.recycle()
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    try { retriever.release() } catch (_: Exception) {}
                }
            }
        }
    }
}
