package com.glitchbeat

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Всё, что нужно, чтобы продолжить монтаж после перезапуска (аналог «Save as draft» в Quik). */
class Project(
    val id: String, val title: String, val videos: List<Uri>, val audio: Uri?, val audioName: String,
    val theme: String, val seed: Long, val lenSec: Float, val ratio: String, val clips: List<Clip>,
    val beats: Beats?, val cands: List<Cand>, val origGain: Float, val musicGain: Float, val outro: Boolean,
    val titleFont: Int, val fxScale: Float)

class DraftInfo(val id: String, val title: String, val updated: Long, val clips: Int, val totalMs: Long, val thumbUri: Uri?, val thumbMs: Long)

private fun JSONObject.f(k: String, d: Float) = optDouble(k, d.toDouble()).toFloat()
private fun arr(l: List<Double>) = JSONArray().also { a -> l.forEach { a.put(it) } }
private fun dbls(a: JSONArray?): List<Double> = if (a == null) emptyList() else List(a.length()) { a.getDouble(it) }

object ProjectIO {
    private fun gradeJ(g: Grade) = JSONObject().put("e", g.exp.toDouble()).put("c", g.con.toDouble()).put("s", g.sat.toDouble())
        .put("r", g.r.toDouble()).put("g", g.g.toDouble()).put("b", g.b.toDouble())
        .put("hi", g.hi.toDouble()).put("sh", g.sh.toDouble()).put("t", g.temp.toDouble()).put("v", g.vib.toDouble())
    private fun grade(o: JSONObject) = Grade(o.f("e", 0f), o.f("c", 1f), o.f("s", 1f), o.f("r", 1f), o.f("g", 1f), o.f("b", 1f),
        o.f("hi", 0f), o.f("sh", 0f), o.f("t", 0f), o.f("v", 0f))

    private fun clipJ(c: Clip) = JSONObject().put("uri", c.uri.toString()).put("st", c.startMs).put("len", c.lenMs)
        .put("fxT", c.fx.type.name).put("fxS", c.fx.strength.toDouble()).put("fxB", c.fx.beatSec.toDouble())
        .put("src", c.srcMs).put("grade", gradeJ(c.grade))
        .put("adj", JSONObject().put("e", c.adj.exp.toDouble()).put("c", c.adj.con.toDouble()).put("hi", c.adj.hi.toDouble())
            .put("sh", c.adj.sh.toDouble()).put("t", c.adj.temp.toDouble()).put("v", c.adj.vib.toDouble()))
        .put("speed", c.speed.toDouble()).put("vol", c.vol.toDouble()).put("fh", c.flipH).put("fv", c.flipV).put("rot", c.rot)
        .put("fit", c.fit).put("zoom", c.zoom.toDouble()).put("px", c.panX.toDouble()).put("py", c.panY.toDouble())
        .put("base", c.baseMs)
        .put("fxManual", c.fxManual)
        .put("gradeManual", c.gradeManual)
        .put("motion", c.motion.name)
        .put("motionStrength", c.motionStrength.toDouble())
        .put("fadeInMs", c.fadeInMs)
        .put("fadeOutMs", c.fadeOutMs)
        .also { j -> c.overlay?.let { o -> j.put("ov", JSONObject().put("k", o.kind.name).put("t", o.text).put("f", o.font).put("c", o.color).put("asset", o.asset)) } }

    private fun clip(o: JSONObject): Clip {
        val a = o.optJSONObject("adj")
        val ov = o.optJSONObject("ov")
        return Clip(Uri.parse(o.getString("uri")), o.getLong("st"), o.getLong("len"),
            Fx(FxType.valueOf(o.getString("fxT")), o.f("fxS", 0.5f), o.f("fxB", 0.5f)),
            srcMs = o.optLong("src", 0), grade = o.optJSONObject("grade")?.let { grade(it) } ?: Grade(),
            adj = if (a == null) Adjust() else Adjust(a.f("e", 0f), a.f("c", 1f), a.f("hi", 0f), a.f("sh", 0f), a.f("t", 0f), a.f("v", 0f)),
            speed = o.f("speed", 1f), vol = o.f("vol", 1f), flipH = o.optBoolean("fh"), flipV = o.optBoolean("fv"), rot = o.optInt("rot"),
            fit = o.optBoolean("fit"), zoom = o.f("zoom", 1f), panX = o.f("px", 0f), panY = o.f("py", 0f),
            overlay = ov?.let { Overlay(OvKind.valueOf(it.getString("k")), it.getString("t"), it.optInt("f"), it.optLong("c", 0xFFF2E6E1), it.optString("asset", "")) },
            baseMs = o.optLong("base", o.getLong("len")),
            fxManual = o.optBoolean("fxManual", false),
            gradeManual = o.optBoolean("gradeManual", false),
            motion = runCatching { MotionPreset.valueOf(o.optString("motion", "NONE")) }.getOrDefault(MotionPreset.NONE),
            motionStrength = o.f("motionStrength", 0.16f),
            fadeInMs = o.optLong("fadeInMs", 0L),
            fadeOutMs = o.optLong("fadeOutMs", 0L))
    }

    fun toJson(p: Project, updated: Long): JSONObject {
        val j = JSONObject().put("id", p.id).put("title", p.title).put("updated", updated)
            .put("videos", JSONArray().also { a -> p.videos.forEach { a.put(it.toString()) } })
            .put("audio", p.audio?.toString() ?: "").put("audioName", p.audioName)
            .put("theme", p.theme).put("seed", p.seed).put("lenSec", p.lenSec.toDouble()).put("ratio", p.ratio)
            .put("clips", JSONArray().also { a -> p.clips.forEach { a.put(clipJ(it)) } })
            .put("cands", JSONArray().also { a -> p.cands.forEach { a.put(JSONObject().put("u", it.uri.toString()).put("t", it.t).put("s", it.score.toDouble()).put("d", it.vdur)) } })
            .put("origGain", p.origGain.toDouble()).put("musicGain", p.musicGain.toDouble()).put("outro", p.outro)
            .put("font", p.titleFont).put("fxScale", p.fxScale.toDouble())
        p.beats?.let { b ->
            j.put("beats", JSONObject().put("b", arr(b.beats)).put("d", arr(b.down)).put("bpm", b.bpm).put("drop", b.drop)
                .put("dur", b.duration).put("fps", b.fps).put("en", arr(b.energy.map { Math.round(it * 1000) / 1000.0 })))
        }
        return j
    }

    fun fromJson(j: JSONObject): Project {
        val b = j.optJSONObject("beats")?.let {
            Beats(dbls(it.getJSONArray("b")), dbls(it.getJSONArray("d")), it.getDouble("bpm"), it.getDouble("drop"), it.getDouble("dur"),
                dbls(it.optJSONArray("en")).map { v -> v.toFloat() }.toFloatArray(), it.optDouble("fps", 1.0))
        }
        val cj = j.optJSONArray("cands") ?: JSONArray()
        val cands = List(cj.length()) { i -> cj.getJSONObject(i).let { Cand(Uri.parse(it.getString("u")), it.getDouble("t"), it.getDouble("s").toFloat(), it.getDouble("d")) } }
        val clj = j.getJSONArray("clips")
        val vj = j.getJSONArray("videos")
        val au = j.optString("audio", "")
        return Project(j.getString("id"), j.optString("title", "Мой монтаж"), List(vj.length()) { Uri.parse(vj.getString(it)) },
            if (au.isEmpty()) null else Uri.parse(au), j.optString("audioName", ""), j.optString("theme", "Авто"), j.optLong("seed", 1),
            j.f("lenSec", 30f), j.optString("ratio", "V916"), List(clj.length()) { clip(clj.getJSONObject(it)) }, b, cands,
            j.f("origGain", 0f), j.f("musicGain", 1f), j.optBoolean("outro", false), j.optInt("font", 0), j.f("fxScale", 1f))
    }
}

object Drafts {
    private fun dir(ctx: Context) = File(ctx.filesDir, "drafts").also { it.mkdirs() }

    fun save(ctx: Context, p: Project) {
        File(dir(ctx), "${p.id}.json").writeText(ProjectIO.toJson(p, System.currentTimeMillis()).toString())
    }

    fun load(ctx: Context, id: String): Project? = try {
        ProjectIO.fromJson(JSONObject(File(dir(ctx), "$id.json").readText()))
    } catch (e: Exception) { null }

    fun delete(ctx: Context, id: String) { File(dir(ctx), "$id.json").delete() }

    fun list(ctx: Context): List<DraftInfo> = (dir(ctx).listFiles() ?: emptyArray()).mapNotNull { f ->
        try {
            val j = JSONObject(f.readText())
            val cl = j.getJSONArray("clips")
            var total = 0L
            for (i in 0 until cl.length()) total += cl.getJSONObject(i).getLong("len")
            val first = if (cl.length() > 0) cl.getJSONObject(0) else null
            DraftInfo(j.getString("id"), j.optString("title", "Мой монтаж"), j.optLong("updated"), cl.length(), total,
                first?.let { Uri.parse(it.getString("uri")) }, first?.getLong("st") ?: 0L)
        } catch (e: Exception) { null }
    }.sortedByDescending { it.updated }
}
