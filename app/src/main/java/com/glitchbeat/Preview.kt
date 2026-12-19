package com.glitchbeat

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs
import kotlin.math.max

/**
 * Живой предпросмотр монтажа.
 *
 *  - video: ExoPlayer с плейлистом из клипов (обрезка и скорость — на уровне MediaItem / playbackSpeed)
 *    и тем же шейдером GlitchEffect, что и при экспорте → превью = итоговый результат.
 *  - music: второй ExoPlayer с треком. ЭТО МАСТЕР-ЧАСЫ: видео подстраивается под музыку.
 *
 * Все времена снаружи — «время монтажа» (после скорости). Все методы вызывать на главном потоке.
 */
class Preview(ctx: Context) {
    val live = Live()
    val video: ExoPlayer = ExoPlayer.Builder(ctx).build()
    private val music: ExoPlayer = ExoPlayer.Builder(ctx).build()

    private var clips: List<Clip> = emptyList()
    private var starts = LongArray(0)
    private var lastCorrectionMs = 0L
    private var lastIdx = -1
    private var origGain = 0f
    private var musicGain = 1f
    private var loopA = -1L
    private var loopB = -1L

    var ratio: Ratio = Ratio.V916
        private set
    var previewQuality by mutableIntStateOf(720)
        private set
    var totalMs by mutableLongStateOf(0L)
        private set
    var posMs by mutableLongStateOf(0L)
        private set
    var playing by mutableStateOf(false)
        private set

    init {
        video.repeatMode = Player.REPEAT_MODE_OFF
        video.setVideoEffects(effects())
        music.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
    }

    private fun previewSize(r: Ratio): Pair<Int, Int> {
        val scale = previewQuality.toFloat() / max(r.w, r.h)
        val width = (r.w * scale).toInt().coerceAtLeast(2)
        val height = (r.h * scale).toInt().coerceAtLeast(2)
        return (width / 2 * 2) to (height / 2 * 2)
    }

    private fun effects(): List<Effect> {
        val (w, h) = previewSize(ratio)
        return listOf(GlitchEffect(Clip(Uri.EMPTY, 0, 1000, Fx(FxType.NONE, 0f, 0.5f)), w, h, live))
    }

    // ───────────── загрузка ─────────────

    fun setMusic(uri: Uri) {
        music.setMediaItem(MediaItem.fromUri(uri))
        music.prepare()
        music.seekTo(posMs)
    }

    /** Баланс звука: orig — оригинальный звук клипов, mus — музыка. */
    fun setMix(orig: Float, mus: Float) {
        origGain = orig; musicGain = mus
        music.volume = mus.coerceIn(0f, 1f)
        lastIdx = -1
        refresh()
    }

    fun setFxScale(s: Float) { live.fxScale = s; refresh() }

    /** Preview-only quality control. Export resolution and bitrate are not affected. */
    fun changePreviewQuality(maxDimension: Int) {
        val next = maxDimension.coerceIn(480, 960)
        if (next == previewQuality) return
        val wasPlaying = playing
        val keep = posMs
        pause()
        previewQuality = next
        video.setVideoEffects(effects())
        if (clips.isNotEmpty()) {
            load(clips, keepPos = true)
            seek(keep)
        }
        if (wasPlaying) play()
    }

    fun setRatio(r: Ratio) {
        if (r == ratio) return
        ratio = r
        val keep = posMs
        video.setVideoEffects(effects())
        load(clips, true)
        if (clips.isNotEmpty()) seek(keep)
    }

    /** Структура монтажа изменилась (новый план, обрезка, скорость, удаление…) — пересобираем плейлист. */
    fun load(c: List<Clip>, keepPos: Boolean) {
        val keep = if (keepPos) posMs else 0L
        clips = c
        var acc = 0L
        starts = LongArray(c.size) { i -> val s = acc; acc += c[i].lenMs; s }
        totalMs = acc
        lastIdx = -1
        video.setMediaItems(c.map {
            val srcLen = (it.lenMs * it.speed).toLong()
            MediaItem.Builder().setUri(it.uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(it.startMs).setEndPositionMs(it.startMs + srcLen).build()).build()
        })
        video.prepare()
        if (c.isNotEmpty()) seek(keep) else posMs = 0
    }

    /** Поменялись только параметры вида (цвет, эффект, кадр, звук…) — плейлист не трогаем. */
    fun updateClips(c: List<Clip>) {
        clips = c
        lastIdx = -1
        refresh()
    }

    // ───────────── управление ─────────────

    fun play() {
        if (clips.isEmpty()) return
        video.playWhenReady = true
        music.playWhenReady = true
        playing = true
    }

    fun pause() {
        video.playWhenReady = false
        music.playWhenReady = false
        playing = false
    }

    fun toggle() = if (playing) pause() else play()

    /** Зациклить отрезок [a, b) монтажа — так играет редактор клипа. */
    fun setLoop(a: Long, b: Long) { loopA = a; loopB = b }
    fun clearLoop() { loopA = -1; loopB = -1 }

    fun seek(ms: Long) {
        if (clips.isEmpty()) return
        val m = ms.coerceIn(0L, max(0L, totalMs - 1))
        val (i, off) = locate(m)
        if (i != lastIdx) applyItem(i)
        syncLive(i, off)
        video.seekTo(i, (off * clips[i].speed).toLong())
        music.seekTo(m)
        posMs = m
    }

    /** На паузе перерисовывает текущий кадр (после смены эффекта / цвета). */
    fun refresh() {
        if (clips.isEmpty()) return
        val (i, off) = locate(posMs)
        if (i != lastIdx) applyItem(i)
        syncLive(i, off)
        if (!playing) video.seekTo(i, (off * clips[i].speed).toLong())
    }

    /** Индекс клипа, который звучит в момент ms. */
    fun indexAt(ms: Long): Int = if (clips.isEmpty()) -1 else locate(ms).first

    /** UI ticker is throttled to 30 fps; decoding and GL rendering remain on Media3 threads. */
    fun tick() {
        if (clips.isEmpty() || !playing) return
        val g = music.currentPosition.coerceIn(0L, totalMs)
        if (loopB > 0 && g >= loopB - 30) { seek(loopA); return }
        if (g >= totalMs - 40 || video.playbackState == Player.STATE_ENDED) { seek(0); return }
        if (g != posMs) posMs = g
        val vi = video.currentMediaItemIndex.coerceIn(0, clips.size - 1)
        if (vi != lastIdx) applyItem(vi)
        val vOff = (video.currentPosition.coerceAtLeast(0L) / clips[vi].speed).toLong().coerceAtLeast(0L)
        syncLive(vi, vOff)
        val videoGlobalPosition = starts[vi] + vOff
        val now = System.currentTimeMillis()
        if (video.playbackState == Player.STATE_READY &&
            abs(videoGlobalPosition - g) > 240 && now - lastCorrectionMs > 850) {
            val (index, offset) = locate(g)
            if (index != lastIdx) applyItem(index)
            video.seekTo(index, (offset * clips[index].speed).toLong())
            lastCorrectionMs = now
        }
    }

    fun release() { video.release(); music.release() }

    // ───────────── внутреннее ─────────────

    private fun locate(m: Long): Pair<Int, Long> {
        if (starts.isEmpty()) return 0 to 0L
        var low = 0
        var high = starts.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (starts[mid] <= m) low = mid + 1 else high = mid - 1
        }
        val index = high.coerceIn(0, starts.lastIndex)
        return index to (m - starts[index])
    }

    private fun syncLive(i: Int, offMs: Long) {
        if (i !in clips.indices) return
        live.clip = clips[i]
        live.t = offMs / 1000f
    }

    /** Скорость и громкость текущего клипа. */
    private fun applyItem(i: Int) {
        val c = clips.getOrNull(i) ?: return
        video.setPlaybackSpeed(c.speed)
        video.volume = if (c.speed == 1f) (c.vol * origGain).coerceIn(0f, 1f) else 0f
        lastIdx = i
    }
}
