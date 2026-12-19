package com.glitchbeat

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

enum class Screen { HOME, MUSIC, EDITOR }

class Vm(app: Application) : AndroidViewModel(app) {
    val preview = Preview(app)
    private val ctx get() = getApplication<Application>()

    // ───── навигация / главная ─────
    var screen by mutableStateOf(Screen.HOME)
    var homeTab by mutableIntStateOf(0)                       // 0 — Медиа, 1 — Монтажи
    var deviceVideos by mutableStateOf(listOf<DeviceVideo>())
    var tracks by mutableStateOf(listOf<Track>())
    var picked by mutableStateOf(listOf<Uri>())
    var drafts by mutableStateOf(listOf<DraftInfo>())
    var permVideo by mutableStateOf(false)
    var permAudio by mutableStateOf(false)
    var changingMusic by mutableStateOf(false)

    // ───── проект ─────
    private var projectId = UUID.randomUUID().toString()
    var title by mutableStateOf("Мой монтаж")
    var videos by mutableStateOf(listOf<Uri>())
    var audio by mutableStateOf<Uri?>(null)
    var audioName by mutableStateOf("")
    var beats by mutableStateOf<Beats?>(null)
    var cands by mutableStateOf(listOf<Cand>())
    var clips by mutableStateOf(listOf<Clip>())
    var theme by mutableStateOf(Themes.all[0])
    var used by mutableStateOf("")
    var seed = 1L
    var ratio by mutableStateOf(Ratio.V916)
    var lenSec by mutableFloatStateOf(30f)
    var origGain by mutableFloatStateOf(0f)
    var musicGain by mutableFloatStateOf(1f)
    var outro by mutableStateOf(false)
    var titleFont by mutableIntStateOf(0)
    var fxScale by mutableFloatStateOf(1f)

    // ───── редактор ─────
    var selected by mutableIntStateOf(-1)
    var editing by mutableIntStateOf(-1)          // индекс клипа в редакторе клипа
    private var backup: List<Clip> = emptyList()

    var busy by mutableStateOf(false)
    var progress by mutableStateOf(0f)
    var status by mutableStateOf("")

    // экспорт: 0 — нет, 1 — настройки, 2 — идёт, 3 — готово, 4 — ошибка
    var exportPhase by mutableIntStateOf(0)
    var exportSettings by mutableStateOf(ExportSettings())
    var exportProgress by mutableFloatStateOf(0f)
    var exportUri by mutableStateOf<Uri?>(null)
    var exportMsg by mutableStateOf("")
    private var transformer: Transformer? = null
    private var exporting = false

    val beatMs: Double get() = 60000.0 / (beats?.bpm ?: 120.0)
    val totalMs: Long get() = clips.sumOf { it.lenMs }

    // ───────────── главная: медиа, музыка, черновики ─────────────

    private fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    fun refreshDevice() {
        permVideo = if (Build.VERSION.SDK_INT >= 33) has(Manifest.permission.READ_MEDIA_VIDEO) else has(Manifest.permission.READ_EXTERNAL_STORAGE)
        permAudio = if (Build.VERSION.SDK_INT >= 33) has(Manifest.permission.READ_MEDIA_AUDIO) else has(Manifest.permission.READ_EXTERNAL_STORAGE)
        viewModelScope.launch {
            if (permVideo) {
                val extra = deviceVideos.filter { d -> d.durMs == 0L }   // добавленные через «Файлы»
                deviceVideos = extra + withContext(Dispatchers.IO) { Library.videos(ctx) }
            }
            if (permAudio) tracks = withContext(Dispatchers.IO) { Library.tracks(ctx) }
            drafts = withContext(Dispatchers.IO) { Drafts.list(ctx) }
        }
    }

    fun togglePick(u: Uri) { picked = if (u in picked) picked - u else picked + u }

    private fun persist(u: Uri) {
        try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
    }

    /** Видео выбраны через системный выбор файлов («Файлы…»). */
    fun addPickedFromFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { persist(it) }
        deviceVideos = uris.map { DeviceVideo(it, 0L) } + deviceVideos
        picked = (picked + uris).distinct()
    }

    fun startNew() {
        if (picked.isEmpty()) return
        newProject(picked)
        picked = emptyList()
        changingMusic = false
        screen = Screen.MUSIC
    }

    private fun newProject(v: List<Uri>) {
        preview.pause(); preview.clearLoop()
        projectId = UUID.randomUUID().toString()
        title = "Мой монтаж"; videos = v; audio = null; audioName = ""
        beats = null; cands = emptyList(); clips = emptyList()
        theme = Themes.all[0]; used = ""; seed = 1L; ratio = Ratio.V916
        origGain = 0f; musicGain = 1f; outro = false; titleFont = 0; fxScale = 1f
        selected = -1; editing = -1
        preview.setRatio(Ratio.V916); preview.setMix(0f, 1f); preview.setFxScale(1f)
    }

    private fun nameOf(u: Uri): String = try {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: ""
    } catch (_: Exception) { "" }

    fun pickTrack(uri: Uri, name: String? = null) {
        persist(uri)
        val n = name ?: nameOf(uri).ifEmpty { "Трек" }
        if (changingMusic) changeMusic(uri, n) else create(uri, n)
    }

    // ───────────── анализ ─────────────

    private fun create(a: Uri, name: String) {
        if (videos.isEmpty()) return
        viewModelScope.launch {
            busy = true; progress = 0f; preview.pause(); status = "Слушаю музыку…"
            try {
                audio = a; audioName = name
                val b = BeatAnalyzer.analyze(ctx, a) { progress = it * 0.5f }
                beats = b
                lenSec = Pace.suggested(b).toFloat()
                status = "Ищу лучшие моменты…"
                cands = VideoAnalyzer.analyze(ctx, videos) { progress = 0.5f + it * 0.5f }
                preview.setMusic(a)
                build()
                screen = Screen.EDITOR
                status = ""
            } catch (e: Exception) { status = "Ошибка: ${e.message}" }
            busy = false
        }
    }

    private fun changeMusic(u: Uri, name: String) {
        viewModelScope.launch {
            busy = true; progress = 0f; preview.pause(); status = "Слушаю музыку…"
            try {
                val b = BeatAnalyzer.analyze(ctx, u) { progress = it }
                beats = b; audio = u; audioName = name
                lenSec = Pace.suggested(b).toFloat()
                preview.setMusic(u)
                changingMusic = false
                build()
                screen = Screen.EDITOR
                status = ""
            } catch (e: Exception) { status = "Ошибка: ${e.message}" }
            busy = false
        }
    }

    fun addVideos(add: List<Uri>) {
        if (add.isEmpty()) return
        add.forEach { persist(it) }
        viewModelScope.launch {
            busy = true; progress = 0f; preview.pause(); status = "Ищу лучшие моменты…"
            try {
                videos = (videos + add).distinct()
                cands = VideoAnalyzer.analyze(ctx, videos) { progress = it }
                build()
                status = ""
            } catch (e: Exception) { status = "Ошибка: ${e.message}" }
            busy = false
        }
    }

    // ───────────── монтаж ─────────────

    /** Полная пересборка по теме / длине / seed. Предпросмотр сразу играет с начала. */
    fun build(play: Boolean = true) {
        val b = beats ?: return
        if (cands.isEmpty()) return
        val p = EditPlanner.plan(b, cands, theme, seed, lenSec.toDouble())
        clips = p.clips; used = p.theme.name; selected = -1; editing = -1
        preview.clearLoop()
        preview.load(clips, keepPos = false)
        if (play) preview.play()
    }

    /** Смена оформления темы не пересобирает таймлайн и не трогает ручные настройки клипов. */
    fun pickTheme(t: Theme) {
        theme = t
        val b = beats
        if (b == null || clips.isEmpty()) { build(); return }
        val resolved = if (t.name == "Авто") Themes.auto(b) else t
        used = resolved.name
        clips = EditPlanner.restyle(clips, b, resolved, seed)
        preview.updateClips(clips)
        preview.pause()
        selected = -1
    }

    /** Полная пересборка по ритму выбранной темы доступна отдельным действием. */
    fun rebuildTheme() {
        seed = System.nanoTime()
        build()
    }

    fun reroll() { rebuildTheme() }
    fun setLength(sec: Float) { lenSec = sec; build() }
    fun changeRatio(r: Ratio) { ratio = r; preview.setRatio(r) }

    fun setMix(orig: Float, music: Float) { origGain = orig; musicGain = music; preview.setMix(orig, music) }
    fun setFx(scale: Float) { fxScale = scale; preview.setFxScale(scale) }
    fun setPreviewQuality(maxDimension: Int) { preview.changePreviewQuality(maxDimension) }

    // ───────────── правка клипов ─────────────

    fun startMs(i: Int): Long = clips.take(i).sumOf { it.lenMs }

    /** Тап по клипу в таймлайне: прыгаем к нему и ставим на паузу — эффект «удара» виден в полную силу. */
    fun select(i: Int) {
        selected = i
        preview.pause()
        preview.seek(startMs(i) + 30)
    }

    private fun commit(n: List<Clip>, structural: Boolean) {
        clips = n
        if (structural) { preview.load(n, keepPos = true); refreshLoop() } else preview.updateClips(n)
    }

    fun edit(i: Int, structural: Boolean = false, f: (Clip) -> Clip) {
        val c = clips.getOrNull(i) ?: return
        val edited = f(c)
        val locked = edited.copy(
            fxManual = c.fxManual || edited.fx != c.fx,
            gradeManual = c.gradeManual || edited.grade != c.grade
        )
        commit(clips.toMutableList().also { it[i] = locked }, structural)
    }

    fun editAll(structural: Boolean = false, f: (Clip) -> Clip) =
        commit(clips.map { c ->
            val edited = f(c)
            edited.copy(
                fxManual = c.fxManual || edited.fx != c.fx,
                gradeManual = c.gradeManual || edited.grade != c.grade
            )
        }, structural)

    /** Вернуть выбранному клипу управление эффектом и фильтром от текущей темы. */
    fun unlockThemeOverrides(i: Int) {
        val clip = clips.getOrNull(i) ?: return
        val b = beats ?: return
        val th = if (theme.name == "Авто") Themes.auto(b) else theme
        val restored = clip.copy(
            fx = EditPlanner.themeEffectForClip(clip, b, th, startMs(i), seed),
            grade = th.grade,
            fxManual = false,
            gradeManual = false
        )
        commit(clips.toMutableList().also { it[i] = restored }, false)
    }

    fun unlockAllThemeOverrides() {
        val b = beats ?: return
        val th = if (theme.name == "Авто") Themes.auto(b) else theme
        var cursorMs = 0L
        clips = clips.map { clip ->
            val start = cursorMs
            cursorMs += clip.lenMs
            clip.copy(
                fx = if (clip.fxManual) EditPlanner.themeEffectForClip(clip, b, th, start, seed) else clip.fx,
                grade = if (clip.gradeManual) th.grade else clip.grade,
                fxManual = false,
                gradeManual = false
            )
        }
        preview.updateClips(clips)
    }

    // — редактор клипа: «Готово» / «Отмена» —
    fun openClip(i: Int) {
        if (i !in clips.indices) return
        backup = clips; editing = i; selected = i
        preview.pause()
        preview.seek(startMs(i))
        refreshLoop()
        preview.play()
    }

    fun closeClip(save: Boolean) {
        preview.clearLoop()
        if (!save) { clips = backup; preview.load(clips, keepPos = true) }
        editing = -1
    }

    private fun refreshLoop() {
        val i = editing
        if (i in clips.indices) preview.setLoop(startMs(i), startMs(i) + clips[i].lenMs)
    }

    // — обрезка / длительность / скорость (меняют длину монтажа) —
    private fun srcTotal(c: Clip) = if (c.srcMs > 0) c.srcMs else c.startMs + (c.lenMs * c.speed).toLong()

    fun setTrim(i: Int, startMs: Long, endMs: Long) = edit(i, true) { c ->
        val src = (endMs - startMs).coerceAtLeast(300)
        val len = (src / c.speed).toLong().coerceAtLeast(150)
        c.copy(startMs = startMs, lenMs = len, baseMs = len)
    }.also { preview.seek(startMs(i)) }

    /** Короткий / Обычный / Длинный — длина кратна половине бита, чтобы склейки оставались в ритме. */
    fun durationOf(c: Clip, f: Float): Clip {
        val bm = beatMs
        var len = (Math.round(c.baseMs * f / bm * 2.0) / 2.0 * bm).toLong().coerceAtLeast((bm / 2).toLong())
        val total = srcTotal(c)
        len = min(len, (total / c.speed).toLong())
        val need = (len * c.speed).toLong()
        return c.copy(lenMs = len, startMs = min(c.startMs, total - need).coerceAtLeast(0))
    }

    fun setDuration(i: Int, f: Float) = edit(i, true) { durationOf(it, f) }
    fun setDurationAll(f: Float) = editAll(true) { durationOf(it, f) }

    fun setSpeed(i: Int, s: Float) = edit(i, true) { c ->
        val total = srcTotal(c)
        var len = c.lenMs
        var need = (len * s).toLong()
        if (need > total) { len = (total / s).toLong(); need = (len * s).toLong() }
        c.copy(speed = s, lenMs = len, startMs = min(c.startMs, total - need).coerceAtLeast(0))
    }

    // — таймлайн —
    fun delete(i: Int) {
        if (clips.size <= 1 || i !in clips.indices) return
        val at = startMs(i)
        commit(clips.toMutableList().also { it.removeAt(i) }, true)
        selected = min(i, clips.size - 1)
        preview.seek(min(at, preview.totalMs - 1))
    }

    fun duplicate(i: Int) {
        val c = clips.getOrNull(i) ?: return
        commit(clips.toMutableList().also { it.add(i + 1, c) }, true)
        select(i + 1)
    }

    fun move(i: Int, d: Int) {
        val j = i + d
        if (i !in clips.indices || j !in clips.indices) return
        commit(clips.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }, true)
        selected = j
        preview.pause(); preview.seek(startMs(j) + 30)
    }

    /** Заменить момент клипа на другой интересный кадр из исходников. */
    fun reshoot(i: Int) {
        val c = clips.getOrNull(i) ?: return
        val len = c.lenMs * c.speed / 1000.0
        val pool = cands.filter { it.vdur >= len + 0.1 && !(it.uri == c.uri && abs(it.t - c.startMs / 1000.0) < 1.0) }
        if (pool.isEmpty()) return
        val w = pool.map { it.score.toDouble().pow(2) + 0.05 }
        var r = Random.nextDouble() * w.sum(); var k = 0
        while (k < w.size - 1 && r > w[k]) { r -= w[k]; k++ }
        val n = pool[k]
        val st = n.t.coerceAtMost(n.vdur - len).coerceAtLeast(0.0)
        commit(clips.toMutableList().also { it[i] = c.copy(uri = n.uri, startMs = (st * 1000).toLong(), srcMs = (n.vdur * 1000).toLong()) }, true)
        preview.pause(); preview.seek(startMs(i) + 30)
    }

    // — тема: фильтр / шрифт —
    fun applyFilter(g: Grade) = editAll { it.copy(grade = g) }

    fun changeTitleFont(f: Int) { titleFont = f; editAll { c -> c.copy(overlay = c.overlay?.copy(font = f)) } }

    // ───────────── черновики ─────────────

    private fun snapshot() = Project(projectId, title, videos, audio, audioName, theme.name, seed, lenSec, ratio.name, clips,
        beats, cands, origGain, musicGain, outro, titleFont, fxScale)

    fun saveDraft() {
        if (clips.isEmpty()) return
        val p = snapshot()
        viewModelScope.launch(Dispatchers.IO) { Drafts.save(ctx, p) }
        drafts = (listOf(DraftInfo(p.id, p.title, System.currentTimeMillis(), p.clips.size, p.clips.sumOf { it.lenMs },
            p.clips.firstOrNull()?.uri, p.clips.firstOrNull()?.startMs ?: 0L)) + drafts.filter { it.id != p.id })
    }

    fun leaveEditor() {
        preview.pause(); preview.clearLoop()
        saveDraft()
        screen = Screen.HOME
        homeTab = 1
    }

    fun openDraft(id: String) {
        viewModelScope.launch {
            val p = withContext(Dispatchers.IO) { Drafts.load(ctx, id) }
            if (p == null) { status = "Не удалось открыть монтаж"; return@launch }
            preview.pause(); preview.clearLoop()
            projectId = p.id; title = p.title; videos = p.videos; audio = p.audio; audioName = p.audioName
            theme = Themes.all.firstOrNull { it.name == p.theme } ?: Themes.all[0]
            seed = p.seed; lenSec = p.lenSec
            ratio = Ratio.values().firstOrNull { it.name == p.ratio } ?: Ratio.V916
            beats = p.beats; cands = p.cands
            origGain = p.origGain; musicGain = p.musicGain; outro = p.outro; titleFont = p.titleFont; fxScale = p.fxScale
            used = theme.name; selected = -1; editing = -1
            clips = p.clips
            p.audio?.let { preview.setMusic(it) }
            preview.setRatio(ratio); preview.setMix(origGain, musicGain); preview.setFxScale(fxScale)
            preview.load(clips, keepPos = false)
            screen = Screen.EDITOR
            preview.play()
        }
    }

    fun deleteDraft(id: String) {
        drafts = drafts.filter { it.id != id }
        viewModelScope.launch(Dispatchers.IO) { Drafts.delete(ctx, id) }
    }

    // ───────────── экспорт ─────────────

    fun openExport() { preview.pause(); exportPhase = 1 }

    fun startExport() {
        val a = audio ?: return
        if (clips.isEmpty()) return
        val out = File(ctx.cacheDir, "out.mp4").also { it.delete() }
        exportPhase = 2; exportProgress = 0f; exportUri = null; exporting = true
        try {
            val t = Exporter.start(ctx, clips, a, ratio, exportSettings, Mix(origGain, musicGain), outro, fxScale, out,
                onDone = {
                    exporting = false
                    viewModelScope.launch {
                        val u = withContext(Dispatchers.IO) { save(out) }
                        exportUri = u
                        exportMsg = if (u == null) "Не удалось сохранить файл" else ""
                        exportPhase = if (u != null) 3 else 4
                    }
                },
                onError = { exporting = false; exportMsg = it.message ?: "Неизвестная ошибка"; exportPhase = 4 })
            transformer = t
            viewModelScope.launch {
                val h = ProgressHolder()
                while (exporting) {
                    if (t.getProgress(h) != Transformer.PROGRESS_STATE_NOT_STARTED) exportProgress = h.progress / 100f
                    delay(300)
                }
            }
        } catch (e: Exception) { exporting = false; exportMsg = e.message ?: "Ошибка"; exportPhase = 4 }
    }

    fun cancelExport() {
        exporting = false
        transformer?.cancel()
        exportPhase = 0
    }

    private fun save(f: File): Uri? {
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "glitchbeat_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/GlitchBeat")
        }
        val r = ctx.contentResolver
        val u = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
        r.openOutputStream(u)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        return u
    }

    override fun onCleared() { preview.release(); super.onCleared() }
}
