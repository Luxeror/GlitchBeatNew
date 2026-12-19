package com.glitchbeat

import android.net.Uri
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

enum class FxType { NONE, GLITCH, PUNCH, FLASH, INVERT, VHS }
data class Fx(val type: FxType, val strength: Float, val beatSec: Float)

/** Движение камеры внутри клипа. Анимация вычисляется по времени и одинаково работает в preview/export. */
enum class MotionPreset(val label: String) {
    NONE("Статика"),
    PUSH_IN("Наезд"),
    PULL_OUT("Отъезд"),
    PAN_LEFT("Сдвиг влево"),
    PAN_RIGHT("Сдвиг вправо"),
    PAN_UP("Сдвиг вверх"),
    PAN_DOWN("Сдвиг вниз"),
    FLOAT("Плавание"),
    BEAT_PULSE("Пульс в бит"),
    HANDHELD("Ручная камера")
}

enum class OvKind { TITLE, CAPTION, STICKER, IMAGE }
/** Текст или полноэкранный графический слой поверх клипа. */
data class Overlay(
    val kind: OvKind,
    val text: String,
    val font: Int = 0,
    val color: Long = 0xFFF2E6E1,
    val asset: String = ""
)

/**
 * Клип монтажа. lenMs — длительность В МОНТАЖЕ; из исходника берётся lenMs * speed.
 * baseMs — «обычная» длина по плану (от неё считаются Короткий / Длинный).
 * fxManual и gradeManual защищают ручные настройки от последующей смены музыкальной темы.
 */
data class Clip(
    val uri: Uri, val startMs: Long, val lenMs: Long, val fx: Fx,
    val srcMs: Long = 0L,
    val grade: Grade = Grade(), val adj: Adjust = Adjust(),
    val speed: Float = 1f, val vol: Float = 1f,
    val flipH: Boolean = false, val flipV: Boolean = false, val rot: Int = 0,
    val fit: Boolean = false, val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f,
    val overlay: Overlay? = null, val baseMs: Long = lenMs,
    val fxManual: Boolean = false, val gradeManual: Boolean = false,
    val motion: MotionPreset = MotionPreset.NONE,
    val motionStrength: Float = 0.16f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
)

/** Тема хранит ритм склеек, цвет, палитру эффектов и короткое название для карточки. */
class Theme(
    val name: String, val grade: Grade, val pre: Double, val post: Double, val pool: List<FxType>, val maxStr: Float,
    val accent: Long = 0xFFD7141F, val desc: String = "", val label: String = name
)
class Plan(val clips: List<Clip>, val theme: Theme)

object Themes {
    private fun g(n: String) = Grade.presets[n]!!
    private val F = FxType.values().filter { it != FxType.NONE }

    // Темы специально отличаются не только фильтром: у каждой свой темп склеек,
    // характер эффектов и реакция на музыкальную энергию.
    val all = listOf(
        Theme("Авто", Grade(), 4.0, 1.0, emptyList(), 1f, 0xFFD7141F, "Подбор по темпу и энергии трека", "АВТО"),
        Theme("Cinematic", g("Холодное кино"), 4.0, 2.0, listOf(FxType.PUNCH, FxType.FLASH, FxType.NONE), 0.55f, 0xFF4FC3F7, "Плавный ритм, холодная кинопалитра", "CINEMATIC"),
        Theme("Epic", g("Бирюза и оранж"), 2.0, 1.0, listOf(FxType.PUNCH, FxType.FLASH, FxType.NONE), 0.72f, 0xFFFFB74D, "Масштабные кадры и сильные акценты", "EPIC"),
        Theme("Action", g("Закат"), 1.0, 0.5, listOf(FxType.PUNCH, FxType.FLASH, FxType.GLITCH), 0.9f, 0xFFFF7043, "Быстрые склейки и энергия движения", "ACTION"),
        Theme("Memories", g("Сепия"), 4.0, 2.0, listOf(FxType.NONE, FxType.VHS), 0.35f, 0xFFFFCC80, "Тёплая плёнка и мягкие переходы", "MEMORIES"),
        Theme("Dark Urban", g("Нуар"), 2.0, 1.0, listOf(FxType.VHS, FxType.GLITCH, FxType.NONE), 0.72f, 0xFF90A4AE, "Ночной город и глубокий контраст", "DARK URBAN"),
        Theme("Beat Flow", g("Неон"), 2.0, 0.5, listOf(FxType.PUNCH, FxType.FLASH, FxType.GLITCH), 0.85f, 0xFF40C4FF, "Склейки чаще на сильных музыкальных долях", "BEAT FLOW"),
        Theme("Blood", g("Кровь"), 2.0, 1.0, listOf(FxType.GLITCH, FxType.FLASH, FxType.PUNCH, FxType.NONE, FxType.INVERT), 0.9f, 0xFFFF2D3D, "Красный цвет и рваные акценты", "BLOOD"),
        Theme("Dark Fantasy", g("Тёмное фэнтези"), 4.0, 1.0, listOf(FxType.GLITCH, FxType.FLASH, FxType.NONE, FxType.VHS), 0.8f, 0xFFAB47BC, "Мрачная палитра и цифровые всплески", "DARK FANTASY"),
        Theme("Neon Party", g("Неон"), 2.0, 1.0, listOf(FxType.PUNCH, FxType.FLASH, FxType.GLITCH, FxType.INVERT), 1f, 0xFFE040FB, "Яркий неон и клубная энергия", "NEON PARTY"),
        Theme("VHS Retro", g("VHS"), 2.0, 1.0, listOf(FxType.VHS, FxType.GLITCH, FxType.NONE), 0.72f, 0xFFFFB300, "Ретро-плёнка, шум и сканлайны", "VHS RETRO"),
        Theme("Dream", g("Выцветший"), 4.0, 2.0, listOf(FxType.NONE, FxType.VHS), 0.3f, 0xFFB39DDB, "Мягкая, воздушная и спокойная подача", "DREAM"),
        Theme("Minimal", g("Нейтрал"), 4.0, 2.0, listOf(FxType.NONE, FxType.PUNCH), 0.25f, 0xFFB0BEC5, "Чистый монтаж без лишних искажений", "MINIMAL"),
        Theme("Noir", g("Багровый нуар"), 2.0, 1.0, listOf(FxType.NONE, FxType.GLITCH), 0.5f, 0xFF78909C, "Контрастный монохромный нуар", "NOIR"),
        Theme("Hype", Grade(0f, 1.25f, 1.3f), 1.0, 0.5, listOf(FxType.PUNCH, FxType.GLITCH, FxType.FLASH, FxType.INVERT), 1f, 0xFF00E676, "Частые склейки и максимум драйва", "HYPE"),
        Theme("Chaos", Grade(), 0.5, 0.5, F, 1f, 0xFFFF6D00, "Экспериментальный ритм и эффекты", "CHAOS")
    )

    /** Авто-выбор темы по темпу и средней энергии трека. */
    fun auto(b: Beats): Theme {
        val e = if (b.energy.isEmpty()) 0.5 else b.energy.average()
        val n = when {
            b.bpm < 90 && e < 0.5 -> "Memories"
            b.bpm < 100 -> "Cinematic"
            b.bpm < 115 && e > 0.55 -> "Dark Fantasy"
            b.bpm < 130 -> "Blood"
            b.bpm < 150 -> "Beat Flow"
            else -> "Hype"
        }
        return all.first { it.name == n }
    }
}

/** Варианты длины монтажа — все заканчиваются на сильной доле, чтобы финал попадал в музыку. */
object Pace {
    fun snap(b: Beats, sec: Double): Double = b.down.minByOrNull { abs(it - sec) } ?: sec
    fun suggested(b: Beats) = snap(b, min(30.0, b.duration))
    fun social(b: Beats) = snap(b, min(15.0, b.duration))
    fun full(b: Beats) = snap(b, min(120.0, b.duration))
}

object EditPlanner {
    private fun effect(theme: Theme, energy: Float, isDrop: Boolean, beatSec: Float, random: Random): Fx {
        val type = when {
            theme.pool.isEmpty() -> FxType.NONE
            isDrop && FxType.GLITCH in theme.pool -> FxType.GLITCH
            energy < 0.22f && random.nextFloat() < 0.65f -> FxType.NONE
            else -> theme.pool[random.nextInt(theme.pool.size)]
        }
        val strength = if (isDrop) 1f else (0.35f + 0.65f * energy.coerceIn(0f, 1f)) *
            theme.maxStr * (0.85f + 0.15f * random.nextFloat())
        return Fx(type, strength.coerceIn(0f, 1f), beatSec)
    }

    /** Deterministic effect preset for a clip when the user gives control back to the theme. */
    fun themeEffectForClip(clip: Clip, beats: Beats?, theme: Theme, clipStartMs: Long, seed: Long): Fx {
        val beatSec = (60.0 / (beats?.bpm ?: 120.0)).toFloat().coerceAtLeast(0.05f)
        val start = clipStartMs / 1000.0
        val end = (clipStartMs + clip.lenMs) / 1000.0
        val energy = beats?.energyAt((start + end) / 2.0) ?: 0.5f
        val isDrop = beats?.let { it.drop >= start && it.drop < end } ?: false
        val clipIndex = (clipStartMs / clip.lenMs.coerceAtLeast(1L)).toInt()
        return effect(theme, energy, isDrop, beatSec, Random(seed + clipIndex * 7919L))
    }

    /**
     * Сменить музыкальную тему, не трогая выбранные исходники, обрезку,
     * порядок клипов, скорость, кадрирование, звук и титры.
     * Ручные фильтры и эффекты пропускаются благодаря флагам override.
     */
    fun restyle(clips: List<Clip>, beats: Beats, theme: Theme, seed: Long): List<Clip> {
        val beatSec = (60.0 / beats.bpm).toFloat().coerceAtLeast(0.05f)
        var cursorMs = 0L
        return clips.mapIndexed { index, clip ->
            val start = cursorMs / 1000.0
            val end = (cursorMs + clip.lenMs) / 1000.0
            val mid = (start + end) / 2.0
            val energy = beats.energyAt(mid)
            val isDrop = beats.drop >= start && beats.drop < end
            val random = Random(seed + index * 7919L)
            val nextFx = if (clip.fxManual) clip.fx else effect(theme, energy, isDrop, beatSec, random)
            val nextGrade = if (clip.gradeManual) clip.grade else theme.grade
            cursorMs += clip.lenMs
            clip.copy(fx = nextFx, grade = nextGrade)
        }
    }

    fun plan(b: Beats, cands: List<Cand>, chosen: Theme, seed: Long, maxSec: Double = 60.0): Plan {
        val th = if (chosen.name == "Авто") Themes.auto(b) else chosen
        val rnd = Random(seed); val bs = 60.0 / b.bpm; val limit = min(b.duration, maxSec)
        fun at(x: Double): Double { val i = x.toInt().coerceAtMost(b.beats.size - 1); return b.beats[i] + (x - i) * bs }

        // Ритм: медленнее до дропа, быстрее после; на дроп всегда ставится склейка.
        val cuts = arrayListOf(0.0); var x = 0.0
        while (true) {
            val cur = at(x)
            x += if (cur < b.drop - 0.01) th.pre else th.post
            var t = if (x.toInt() >= b.beats.size) limit else at(x)
            if (cur < b.drop - 0.01 && t > b.drop + 0.01) {
                t = b.drop; x = b.beats.indexOfFirst { it >= b.drop - 0.01 }.toDouble().coerceAtLeast(0.0)
            }
            if (t >= limit - 0.1) break
            if (t > cuts.last() + 0.15) cuts += t
        }
        cuts += limit

        val nVideos = cands.map { it.uri }.distinct().size
        val used = ArrayList<Cand>(); var last: Uri? = null; val clips = ArrayList<Clip>()
        for (i in 0 until cuts.size - 1) {
            val s = cuts[i]; val len = cuts[i + 1] - s
            val en = b.energyAt((s + cuts[i + 1]) / 2)
            val isDrop = b.drop >= s && b.drop < cuts[i + 1]
            val ok = cands.filter { it.vdur >= len + 0.1 }.ifEmpty { cands }
            val c = if (isDrop) ok.maxByOrNull { it.score }!! else {
                // громкие места трека <-> самые «активные» кадры; без повторов и перекрытий
                val w = ok.map { candidate ->
                    var v = candidate.score.toDouble().pow(2) + 0.05
                    v *= (1.2 - abs(candidate.score - en)).coerceAtLeast(0.2)
                    if (used.any { it.uri == candidate.uri && abs(it.t - candidate.t) < len + 1.5 }) v *= 0.05
                    if (nVideos > 1 && candidate.uri == last) v *= 0.3
                    v
                }
                var r = rnd.nextDouble() * w.sum(); var k = 0
                while (k < w.size - 1 && r > w[k]) { r -= w[k]; k++ }
                ok[k]
            }
            used += c; last = c.uri
            val l = min(len, c.vdur)
            val st = c.t.coerceAtMost(c.vdur - l).coerceAtLeast(0.0)
            val fx = effect(th, en, isDrop, bs.toFloat(), rnd)
            clips += Clip(c.uri, (st * 1000).toLong(), (l * 1000).toLong(), fx,
                srcMs = (c.vdur * 1000).toLong(), grade = th.grade)
        }
        return Plan(clips, th)
    }
}
