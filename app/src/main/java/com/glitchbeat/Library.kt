package com.glitchbeat

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

class DeviceVideo(val uri: Uri, val durMs: Long)
class Track(val uri: Uri, val title: String, val artist: String, val durMs: Long)

/** Видео и музыка устройства (аналог «Media» и «Music library» в Quik). */
object Library {
    fun videos(ctx: Context): List<DeviceVideo> {
        val out = ArrayList<DeviceVideo>()
        try {
            val base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ctx.contentResolver.query(base, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DURATION),
                null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
                val ii = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val di = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext() && out.size < 600) {
                    val d = c.getLong(di)
                    if (d >= 1000) out += DeviceVideo(ContentUris.withAppendedId(base, c.getLong(ii)), d)
                }
            }
        } catch (_: SecurityException) {}
        return out
    }

    fun tracks(ctx: Context): List<Track> {
        val out = ArrayList<Track>()
        try {
            val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val proj = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
            ctx.contentResolver.query(base, proj,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 30000", null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { c ->
                while (c.moveToNext() && out.size < 2000) {
                    val artist = c.getString(2) ?: ""
                    out += Track(ContentUris.withAppendedId(base, c.getLong(0)), c.getString(1) ?: "Без названия",
                        if (artist == "<unknown>") "" else artist, c.getLong(3))
                }
            }
        } catch (_: SecurityException) {}
        return out
    }
}
