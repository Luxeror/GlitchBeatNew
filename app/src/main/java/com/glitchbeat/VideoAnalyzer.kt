package com.glitchbeat

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

class Cand(val uri: Uri, val t: Double, val score: Float, val vdur: Double)

object VideoAnalyzer {
    private const val FRAME_SIZE = 48
    private const val MAX_SAMPLES_PER_VIDEO = 100

    /** Analyze a bounded set of scaled frames rather than decoding every full-resolution second. */
    suspend fun analyze(ctx: Context, uris: List<Uri>, progress: (Float) -> Unit): List<Cand> =
        withContext(Dispatchers.Default) {
            val out = ArrayList<Cand>()
            if (uris.isEmpty()) return@withContext out

            uris.forEachIndexed { videoIndex, uri ->
                currentCoroutineContext().ensureActive()
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(ctx, uri)
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    val durationSec = durationMs / 1000.0
                    if (durationSec <= 0.3) {
                        progress((videoIndex + 1f) / uris.size)
                        return@forEachIndexed
                    }

                    val stepSec = max(1.25, durationSec / MAX_SAMPLES_PER_VIDEO)
                    val times = ArrayList<Double>(MAX_SAMPLES_PER_VIDEO)
                    val motion = ArrayList<Float>(MAX_SAMPLES_PER_VIDEO)
                    val sharpness = ArrayList<Float>(MAX_SAMPLES_PER_VIDEO)
                    val brightness = ArrayList<Float>(MAX_SAMPLES_PER_VIDEO)
                    val pixels = IntArray(FRAME_SIZE * FRAME_SIZE)
                    var previous: FloatArray? = null
                    var t = 0.0
                    var sampleIndex = 0

                    while (t < durationSec - 0.15 && sampleIndex < MAX_SAMPLES_PER_VIDEO) {
                        currentCoroutineContext().ensureActive()
                        val timeUs = (t * 1_000_000.0).toLong()
                        val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, FRAME_SIZE, FRAME_SIZE)
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }

                        if (frame != null) {
                            val small = if (frame.width == FRAME_SIZE && frame.height == FRAME_SIZE) frame
                                else Bitmap.createScaledBitmap(frame, FRAME_SIZE, FRAME_SIZE, true)
                            try {
                                small.getPixels(pixels, 0, FRAME_SIZE, 0, 0, FRAME_SIZE, FRAME_SIZE)
                                val gray = FloatArray(pixels.size)
                                var luminanceSum = 0f
                                for (p in pixels.indices) {
                                    val color = pixels[p]
                                    val value = ((color shr 16 and 255) * 0.299f +
                                        (color shr 8 and 255) * 0.587f + (color and 255) * 0.114f) / 255f
                                    gray[p] = value
                                    luminanceSum += value
                                }

                                var lapSum = 0f
                                var lapSquaredSum = 0f
                                for (y in 1 until FRAME_SIZE - 1) {
                                    for (x in 1 until FRAME_SIZE - 1) {
                                        val center = y * FRAME_SIZE + x
                                        val lap = 4f * gray[center] - gray[center - 1] - gray[center + 1] -
                                            gray[center - FRAME_SIZE] - gray[center + FRAME_SIZE]
                                        lapSum += lap
                                        lapSquaredSum += lap * lap
                                    }
                                }

                                var movement = 0f
                                val old = previous
                                if (old != null) {
                                    for (p in gray.indices) movement += abs(gray[p] - old[p])
                                    movement /= gray.size
                                }
                                val area = ((FRAME_SIZE - 2) * (FRAME_SIZE - 2)).toFloat()
                                times += t
                                motion += movement
                                sharpness += (lapSquaredSum / area - (lapSum / area) * (lapSum / area)).coerceAtLeast(0f)
                                brightness += luminanceSum / gray.size
                                previous = gray
                            } finally {
                                if (small !== frame) small.recycle()
                                frame.recycle()
                            }
                        }

                        t += stepSec
                        sampleIndex++
                        if (sampleIndex % 2 == 0 || t >= durationSec - 0.15) {
                            progress((videoIndex + (t / durationSec).toFloat().coerceIn(0f, 1f)) / uris.size)
                        }
                    }

                    val motionMax = max(motion.maxOrNull() ?: 1f, 1e-4f)
                    val sharpMax = max(sharpness.maxOrNull() ?: 1f, 1e-6f)
                    for (i in times.indices) {
                        val balancedBrightness = 1f - abs(brightness[i] - 0.5f) * 2f
                        val score = (0.45f * motion[i] / motionMax +
                            0.35f * sharpness[i] / sharpMax + 0.20f * balancedBrightness).coerceIn(0f, 1f)
                        out += Cand(uri, times[i], score, durationSec)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Ignore unreadable media and continue with the rest of the selection.
                } finally {
                    try { retriever.release() } catch (_: Exception) {}
                }
                progress((videoIndex + 1f) / uris.size)
            }
            out
        }
}
