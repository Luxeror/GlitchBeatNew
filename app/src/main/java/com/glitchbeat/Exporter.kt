package com.glitchbeat

import android.content.Context
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.*
import com.google.common.collect.ImmutableList
import java.io.File

enum class Ratio(val label: String, val w: Int, val h: Int) {
    V916("9:16", 720, 1280), H169("16:9", 1280, 720), SQ("1:1", 720, 720), H43("4:3", 960, 720)
}

/** Настройки экспорта (аналог «Save + Share» в Quik): качество, кодек, битрейт. */
data class ExportSettings(val shortSide: Int = 720, val hevc: Boolean = false, val highBitrate: Boolean = false)

/** Баланс звука: orig — оригинальный звук клипов, music — музыка (0..1+). */
data class Mix(val orig: Float = 0f, val music: Float = 1f)

object Exporter {
    fun dims(r: Ratio, shortSide: Int): Pair<Int, Int> {
        val k = shortSide / 720f
        fun ev(x: Int) = ((x * k).toInt() / 2) * 2
        return ev(r.w) to ev(r.h)
    }

    /** Грубая оценка размера файла (МБ) для подсказки в диалоге экспорта. */
    fun estimateMb(r: Ratio, st: ExportSettings, totalMs: Long): Int {
        val (w, h) = dims(r, st.shortSide)
        val bpp = if (st.highBitrate) 0.2 else 0.1
        val bits = w * h * 30.0 * bpp * (if (st.hevc) 0.65 else 1.0) * totalMs / 1000.0
        return (bits / 8 / 1e6).toInt().coerceAtLeast(1)
    }

    private fun volume(gain: Float): AudioProcessor = ChannelMixingAudioProcessor().apply {
        putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(gain))
        putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(gain))
    }

    /** Call on the main thread. Returns the Transformer so the caller can poll getProgress(). */
    fun start(ctx: Context, clips: List<Clip>, music: Uri, ratio: Ratio, st: ExportSettings, mix: Mix, outro: Boolean,
              fxScale: Float, out: File, onDone: () -> Unit, onError: (Exception) -> Unit): Transformer {
        val (w, h) = dims(ratio, st.shortSide)
        var anyAudio = false
        val video = clips.mapIndexed { i, c ->
            val srcLen = (c.lenMs * c.speed).toLong()
            val mi = MediaItem.Builder().setUri(c.uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(c.startMs).setEndPositionMs(c.startMs + srcLen).build()).build()
            val gain = (c.vol * mix.orig).coerceIn(0f, 2f)
            val keepAudio = gain > 0.01f && c.speed == 1f
            if (keepAudio) anyAudio = true
            val vfx = ArrayList<Effect>()
            if (c.speed != 1f) vfx += SpeedChangeEffect(c.speed)
            vfx += GlitchEffect(c, w, h, null, fxScale)
            val ovs = ImmutableList.builder<TextureOverlay>()
            c.overlay?.let { ovs.add(BitmapOverlay.createStaticBitmapOverlay(TitleRenderer.render(ctx, it, w, h))) }
            if (outro && i == clips.lastIndex) ovs.add(BitmapOverlay.createStaticBitmapOverlay(TitleRenderer.outro(w, h)))
            val list = ovs.build()
            if (list.isNotEmpty()) vfx += OverlayEffect(list)
            val afx: List<AudioProcessor> = if (keepAudio) listOf(volume(gain)) else emptyList()
            EditedMediaItem.Builder(mi).setRemoveAudio(!keepAudio).setEffects(Effects(afx, vfx)).build()
        }
        val total = clips.sumOf { it.lenMs }
        val musicFx: List<AudioProcessor> = if (mix.music != 1f) listOf(volume(mix.music.coerceIn(0f, 2f))) else emptyList()
        val audio = EditedMediaItem.Builder(MediaItem.Builder().setUri(music).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setEndPositionMs(total).build()).build())
            .setEffects(Effects(musicFx, emptyList())).build()
        val comp = Composition.Builder(listOf(EditedMediaItemSequence(video), EditedMediaItemSequence(listOf(audio))))
            .experimentalSetForceAudioTrack(anyAudio).build()
        val tb = Transformer.Builder(ctx)
            .setVideoMimeType(if (st.hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
        if (st.highBitrate) {
            val bitrate = (w * h * 30 * 0.2).toInt()
            tb.setEncoderFactory(DefaultEncoderFactory.Builder(ctx)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build()).build())
        }
        val t = tb.addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, r: ExportResult) = onDone()
            override fun onError(composition: Composition, r: ExportResult, e: ExportException) = onError(e)
        }).build()
        t.start(comp, out.absolutePath)
        return t
    }
}
