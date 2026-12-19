package com.glitchbeat

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.max
import kotlin.math.roundToInt

private enum class EditTab(val label: String, val icon: ImageVector) {
    THEMES("Темы", Icons.Default.AutoAwesome),
    MUSIC("Музыка", Icons.Default.MusicNote),
    FORMAT("Формат", Icons.Default.AspectRatio),
    LENGTH("Длина", Icons.Default.Schedule),
    TIMELINE("Клипы", Icons.Default.Movie),
    MORE("Ещё", Icons.Default.Tune)
}

private val PanelHeight = 204.dp

// ───────────────────────── экран ─────────────────────────

@Composable
fun EditorScreen(vm: Vm) {
    var tab by remember { mutableStateOf<EditTab?>(EditTab.THEMES) }
    var renaming by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.leaveEditor() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Bone) }
            Row(Modifier.weight(1f).clickable { renaming = true }, verticalAlignment = Alignment.CenterVertically) {
                Text(vm.title, fontFamily = Head, fontSize = 19.sp, color = Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(6.dp)); Icon(Icons.Default.Edit, null, Modifier.size(14.dp), tint = Dim)
            }
            BButton("Экспорт", icon = Icons.Default.FileDownload) { vm.openExport() }
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Blood, Color.Transparent))))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            val ar = vm.ratio.w / vm.ratio.h.toFloat()
            val w = minOf(maxWidth, maxHeight * ar)
            Box(Modifier.align(Alignment.Center).size(w, w / ar)) { PreviewSurface(vm) }
        }
        Transport(vm)

        if (vm.editing >= 0) ClipEditor(vm)
        else {
            tab?.let { t ->
                Box(Modifier.fillMaxWidth().height(PanelHeight).background(Panel).padding(vertical = 10.dp)) {
                    when (t) {
                        EditTab.THEMES -> ThemesPanel(vm)
                        EditTab.MUSIC -> MusicPanel(vm)
                        EditTab.FORMAT -> FormatPanel(vm)
                        EditTab.LENGTH -> LengthPanel(vm)
                        EditTab.TIMELINE -> TimelinePanel(vm)
                        EditTab.MORE -> MorePanel(vm)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Ink)) {
                EditTab.values().forEach { t ->
                    val sel = tab == t
                    val c = if (sel) Blood else Dim
                    Column(Modifier.weight(1f).clickable { tab = if (sel) null else t }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(t.icon, t.label, tint = c, modifier = Modifier.size(22.dp))
                        Text(t.label, color = if (sel) Bone else Dim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (renaming) RenameDialog(vm) { renaming = false }
}

@Composable
private fun RenameDialog(vm: Vm, onClose: () -> Unit) {
    var s by remember { mutableStateOf(vm.title) }
    AlertDialog(onDismissRequest = onClose, containerColor = Panel2,
        title = { Text("Название монтажа", color = Bone, fontFamily = Head) },
        text = { OutlinedTextField(s, { s = it }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blood, unfocusedBorderColor = Line, cursorColor = Blood, focusedTextColor = Bone, unfocusedTextColor = Bone)) },
        confirmButton = { TextButton({ if (s.isNotBlank()) vm.title = s.trim(); onClose() }) { Text("Готово", color = Ember) } },
        dismissButton = { TextButton(onClose) { Text("Отмена", color = Dim) } })
}

// ───────────────────────── предпросмотр ─────────────────────────

@Composable
private fun PreviewSurface(vm: Vm) {
    val p = vm.preview
    val context = LocalContext.current
    val accent = Color(Themes.all.firstOrNull { it.name == vm.used }?.accent ?: 0xFFD7141F)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color.Black).border(1.dp, Line, RoundedCornerShape(10.dp))) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    player = p.video
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize())

        // титры / подпись поверх кадра — рисуются тем же рендерером, что и при экспорте
        val cur = p.indexAt(p.posMs)
        val ov = vm.clips.getOrNull(cur)?.overlay
        if (ov != null) {
            val bmp = remember(ov, vm.ratio) { TitleRenderer.render(context, ov, vm.ratio.w / 2, vm.ratio.h / 2).asImageBitmap() }
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        if (vm.outro && cur >= 0 && cur == vm.clips.lastIndex) {
            val bmp = remember(vm.ratio) { TitleRenderer.outro(vm.ratio.w / 2, vm.ratio.h / 2).asImageBitmap() }
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }

        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { p.toggle() })
        if (!p.playing) {
            Icon(Icons.Default.PlayArrow, "Играть", tint = Bone,
                modifier = Modifier.align(Alignment.Center).size(72.dp).background(Color(0x99080405), CircleShape).border(1.5.dp, Blood, CircleShape).padding(14.dp))
        }
        Row(Modifier.align(Alignment.TopStart).padding(10.dp).background(Color(0x99080405), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(accent, CircleShape)); Spacer(Modifier.width(6.dp))
            Text(vm.used, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Bone)
        }
    }
}

// ───────────────────────── транспорт + таймлайн ─────────────────────────

@Composable
private fun Transport(vm: Vm) {
    val p = vm.preview
    val total = max(1L, p.totalMs)
    val beatsSec = vm.beats?.beats ?: emptyList()
    val downs = vm.beats?.down ?: emptyList()
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ p.toggle() }) { Icon(if (p.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = Bone) }
            Text("${fmt(p.posMs)} / ${fmt(p.totalMs)}", fontSize = 13.sp, color = Dim)
            Spacer(Modifier.weight(1f))
            vm.beats?.let { Text("%.0f BPM".format(it.bpm), fontSize = 13.sp, color = Dim) }
            Spacer(Modifier.width(4.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(40.dp)
            .pointerInput(total) { detectTapGestures { o -> p.seek((o.x / size.width * total).toLong()) } }
            .pointerInput(total) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    p.seek(((change.position.x / size.width).coerceIn(0f, 1f) * total).toLong())
                }
            }) {
            val top = 10.dp.toPx(); val h = size.height - top - 2.dp.toPx()
            beatsSec.forEach { t ->
                val x = size.width * (t * 1000 / total).toFloat()
                if (x <= size.width) drawCircle(Color(0x44F2E6E1), 1.5.dp.toPx(), Offset(x, 4.dp.toPx()))
            }
            downs.forEach { t ->
                val x = size.width * (t * 1000 / total).toFloat()
                if (x <= size.width) drawCircle(Color(0xAAF2E6E1), 2.5.dp.toPx(), Offset(x, 4.dp.toPx()))
            }
            var x = 0f
            val cur = p.indexAt(p.posMs)
            vm.clips.forEachIndexed { i, c ->
                val w = size.width * c.lenMs / total
                val col = c.fx.type.color().copy(alpha = if (i == cur) 1f else 0.55f)
                drawRoundRect(col, Offset(x + 1f, top), Size(max(1f, w - 2f), h), CornerRadius(4.dp.toPx()))
                if (i == vm.selected) drawRoundRect(Color(0xFFF2E6E1), Offset(x + 1f, top), Size(max(1f, w - 2f), h), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                x += w
            }
            val px = size.width * p.posMs / total
            drawRect(Color(0xFFF2E6E1), Offset(px - 1.5f, 6.dp.toPx()), Size(3f, size.height - 6.dp.toPx()))
        }
    }
}

// ───────────────────────── вкладка «Темы» ─────────────────────────

@Composable
private fun ThemesPanel(vm: Vm) {
    var edit by remember { mutableStateOf(false) }
    var sub by remember { mutableIntStateOf(0) }
    val cand = remember(vm.cands) { vm.cands.maxByOrNull { it.score } }
    val autoGrade = vm.beats?.let { Themes.auto(it).grade } ?: Grade()
    val header = if (vm.theme.name == "Авто") "Авто → ${vm.used}" else "${vm.theme.name}: ${vm.theme.desc}"
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelBar(header, if (edit) "К темам" else "Настроить тему", { edit = !edit })
        if (!edit) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Themes.all, key = { it.name }) { t ->
                    val selected = t === vm.theme
                    val accent = Color(t.accent)
                    Box(Modifier.size(92.dp, 138.dp).clip(RoundedCornerShape(10.dp))
                        .border(if (selected) 2.dp else 1.dp, if (selected) Blood else Line, RoundedCornerShape(10.dp))
                        .clickable { vm.pickTheme(t) }) {
                        if (cand != null) Thumb(cand.uri, (cand.t * 1000).toLong(), Modifier.fillMaxSize(), if (t.name == "Авто") autoGrade else t.grade)
                        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.5f), Panel2))))
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6080405)), startY = 150f)))
                        Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(8.dp).background(accent, CircleShape))
                        Text(t.name, Modifier.align(Alignment.BottomStart).padding(8.dp), fontFamily = Head, fontSize = 15.sp, color = Bone, maxLines = 2, lineHeight = 16.sp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BChip("Пересобрать монтаж", false, icon = Icons.Default.Shuffle) { vm.rebuildTheme() }
                BChip("Вернуть правки теме", false) { vm.unlockAllThemeOverrides() }
            }
        } else {
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Фильтр", "Шрифт", "Графика").forEachIndexed { i, n -> BChip(n, sub == i) { sub = i } }
            }
            when (sub) {
                0 -> LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Grade.presets.toList()) { (n, g) -> FilterTile(n, g, cand, vm.clips.firstOrNull()?.grade == g) { vm.applyFilter(g) } }
                }
                1 -> LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(Fonts.names) { i, n ->
                        val sel = vm.titleFont == i
                        Column(Modifier.size(84.dp, 76.dp).clip(RoundedCornerShape(10.dp)).background(if (sel) BloodDeep else Panel2)
                            .border(1.dp, if (sel) Blood else Line, RoundedCornerShape(10.dp)).clickable { vm.changeTitleFont(i) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("Аа", fontSize = 26.sp, color = Bone, fontFamily = FontFamily(Fonts.typeface(i)))
                            Text(n, fontSize = 11.sp, color = Dim)
                        }
                    }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PanelBar("Качество предпросмотра · экспорт не меняется")
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        BChip("480p · плавно", vm.preview.previewQuality == 480) { vm.setPreviewQuality(480) }
                        BChip("720p · баланс", vm.preview.previewQuality == 720) { vm.setPreviewQuality(720) }
                        BChip("960p · чётко", vm.preview.previewQuality == 960) { vm.setPreviewQuality(960) }
                    }
                    LabeledSlider(if (vm.fxScale < 0.05f) "Эффекты: выкл" else "Сила эффектов", vm.fxScale, 0f..1.4f) { vm.setFx(it) }
                    Row(Modifier.padding(horizontal = 14.dp)) {
                        BButton("Пересобрать ритм", icon = Icons.Default.Shuffle, ghost = true) { vm.reroll() }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTile(name: String, g: Grade, cand: Cand?, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(78.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(78.dp, 90.dp).clip(RoundedCornerShape(8.dp)).border(if (selected) 2.dp else 1.dp, if (selected) Blood else Line, RoundedCornerShape(8.dp))) {
            if (cand != null) Thumb(cand.uri, (cand.t * 1000).toLong(), Modifier.fillMaxSize(), g)
        }
        Text(name, fontSize = 11.sp, color = if (selected) Bone else Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

// ───────────────────────── вкладка «Музыка» ─────────────────────────

@Composable
private fun MusicPanel(vm: Vm) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MusicNote, null, tint = Blood)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(vm.audioName.ifEmpty { "Трек" }, color = Bone, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                vm.beats?.let { Text("%.0f BPM • дроп на %.1f с".format(it.bpm, it.drop), color = Dim, fontSize = 12.sp) }
            }
            BChip("Сменить", false) { vm.changingMusic = true; vm.screen = Screen.MUSIC }
            Spacer(Modifier.width(6.dp))
            BChip("К дропу", false) { vm.beats?.let { vm.preview.seek((it.drop * 1000).toLong() - 1500); vm.preview.play() } }
        }
        PanelBar("Звук оригинала")
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BChip("Выкл", vm.origGain < 0.05f) { vm.setMix(0f, 1f) }
            BChip("Микс", vm.origGain in 0.05f..0.7f) { vm.setMix(0.5f, 1f) }
            BChip("Усилить", vm.origGain > 0.7f) { vm.setMix(1f, 0.6f) }
        }
        LabeledSlider("Музыка", vm.musicGain, 0f..1f) { vm.setMix(vm.origGain, it) }
    }
}

// ───────────────────────── вкладка «Формат» ─────────────────────────

@Composable
private fun FormatPanel(vm: Vm) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelBar("Выбери формат")
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Ratio.values().forEach { r ->
                val sel = vm.ratio == r
                Column(Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(10.dp)).background(if (sel) BloodDeep else Panel2)
                    .border(1.dp, if (sel) Blood else Line, RoundedCornerShape(10.dp)).clickable { vm.changeRatio(r) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    RatioGlyph(r, sel)
                    Spacer(Modifier.height(6.dp))
                    Text(r.label, color = if (sel) Bone else Dim, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ───────────────────────── вкладка «Длина» ─────────────────────────

@Composable
private fun LengthPanel(vm: Vm) {
    val b = vm.beats
    var v by remember(vm.lenSec) { mutableStateOf(vm.lenSec) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelBar("Длина монтажа заканчивается на сильной доле — финал попадает в музыку")
        if (b != null) Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val s = Pace.suggested(b).toFloat(); val so = Pace.social(b).toFloat(); val f = Pace.full(b).toFloat()
            BChip("Рекомендуем ${s.roundToInt()} с", vm.lenSec == s) { vm.setLength(s) }
            BChip("Соцсети ${so.roundToInt()} с", vm.lenSec == so) { vm.setLength(so) }
            BChip("Весь трек", vm.lenSec == f) { vm.setLength(f) }
        }
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${v.roundToInt()} с", color = Bone, fontFamily = Head, fontSize = 20.sp, modifier = Modifier.width(60.dp))
            BSlider(v, { v = it }, 8f..(b?.duration?.toFloat()?.coerceAtMost(180f) ?: 60f).coerceAtLeast(9f), Modifier.weight(1f)) {
                if (b != null) vm.setLength(Pace.snap(b, v.toDouble()).toFloat())
            }
        }
        Text("Сейчас в монтаже: ${fmt(vm.totalMs)}", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

// ───────────────────────── вкладка «Клипы» (таймлайн) ─────────────────────────

@Composable
private fun TimelinePanel(vm: Vm) {
    val add = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addVideos(it) }
    val cur = vm.preview.indexAt(vm.preview.posMs)
    val state = rememberLazyListState()
    LaunchedEffect(vm.selected) { if (vm.selected >= 0) state.animateScrollToItem(max(0, vm.selected - 1)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(vm.clips) { i, c ->
                val sel = i == vm.selected
                Box(Modifier.size(78.dp, 92.dp).clip(RoundedCornerShape(10.dp))
                    .border(if (sel) 2.dp else 1.dp, if (sel) Bone else Line, RoundedCornerShape(10.dp))
                    .clickable { if (sel) vm.openClip(i) else vm.select(i) }) {
                    Thumb(c.uri, c.startMs, Modifier.fillMaxSize(), c.effective())
                    Text("${i + 1}", Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0x99080405), RoundedCornerShape(6.dp)).padding(horizontal = 5.dp),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Bone)
                    Text("%.1f".format(c.lenMs / 1000f), Modifier.align(Alignment.TopEnd).padding(5.dp), fontSize = 10.sp, color = Bone)
                    if (c.overlay != null) Text("T", Modifier.align(Alignment.BottomEnd).padding(5.dp), fontSize = 11.sp, color = Ember, fontWeight = FontWeight.Black)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(c.fx.type.color().copy(alpha = if (i == cur) 1f else 0.8f)))
                }
            }
            item {
                Box(Modifier.size(78.dp, 92.dp).clip(RoundedCornerShape(10.dp)).background(Panel2).border(1.dp, Line, RoundedCornerShape(10.dp))
                    .clickable { add.launch(arrayOf("video/*")) }, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Add, null, tint = Blood)
                        Text("Видео", fontSize = 11.sp, color = Dim)
                    }
                }
            }
        }
        val i = vm.selected
        if (i in vm.clips.indices) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.move(i, -1) }, enabled = i > 0) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Левее", tint = if (i > 0) Bone else Line) }
                IconButton({ vm.move(i, 1) }, enabled = i < vm.clips.size - 1) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Правее", tint = if (i < vm.clips.size - 1) Bone else Line) }
                IconButton({ vm.duplicate(i) }) { Icon(Icons.Default.ContentCopy, "Дублировать", tint = Bone) }
                IconButton({ vm.reshoot(i) }) { Icon(Icons.Default.Shuffle, "Другой момент", tint = Bone) }
                IconButton({ vm.delete(i) }, enabled = vm.clips.size > 1) { Icon(Icons.Default.Delete, "Удалить", tint = Blood) }
                Spacer(Modifier.weight(1f))
                BButton("Править", icon = Icons.Default.Edit) { vm.openClip(i) }
                Spacer(Modifier.width(8.dp))
            }
        } else {
            Text("Нажми на клип. Повторный тап открывает инструменты: обрезка, скорость, фильтр, текст…", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
        }
    }
}

// ───────────────────────── вкладка «Ещё» ─────────────────────────

@Composable
private fun MorePanel(vm: Vm) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Подпись GlitchBeat в конце", color = Bone, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(if (vm.outro) "Включена" else "Выключена", color = Dim, fontSize = 12.sp)
            }
            Switch(vm.outro, { vm.outro = it }, colors = SwitchDefaults.colors(checkedThumbColor = Bone, checkedTrackColor = Blood, uncheckedThumbColor = Dim, uncheckedTrackColor = Panel2))
        }
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BButton("Пересобрать", icon = Icons.Default.Shuffle, ghost = true) { vm.reroll() }
            BButton("Сохранить черновик", ghost = true) { vm.saveDraft() }
        }
        Text("Черновик сохраняется и при выходе из редактора.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

// ───────────────────────── экспорт (аналог «Save + Share») ─────────────────────────

@Composable
fun ExportDialog(vm: Vm) {
    val ctx = LocalContext.current
    val phase = vm.exportPhase
    val st = vm.exportSettings
    AlertDialog(
        onDismissRequest = { if (phase != 2) vm.exportPhase = 0 },
        containerColor = Panel2,
        title = { Text(when (phase) { 1 -> "Сохранить и поделиться"; 2 -> "Рендерю видео…"; 3 -> "Готово"; else -> "Не получилось" }, color = Bone, fontFamily = Head) },
        text = {
            when (phase) {
                1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Качество", color = Dim, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(480 to "480p", 720 to "720p", 1080 to "1080p").forEach { (s, n) ->
                            BChip(n, st.shortSide == s) { vm.exportSettings = st.copy(shortSide = s) }
                        }
                    }
                    Text("Кодек", color = Dim, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BChip("H.264 — везде", !st.hevc) { vm.exportSettings = st.copy(hevc = false) }
                        BChip("H.265 — меньше", st.hevc) { vm.exportSettings = st.copy(hevc = true) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Высокий битрейт", color = Bone, fontSize = 14.sp)
                            Text("Лучше картинка, файл больше", color = Dim, fontSize = 12.sp)
                        }
                        Switch(st.highBitrate, { vm.exportSettings = st.copy(highBitrate = it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Bone, checkedTrackColor = Blood, uncheckedThumbColor = Dim, uncheckedTrackColor = Panel))
                    }
                    Text("≈ ${Exporter.estimateMb(vm.ratio, st, vm.totalMs)} МБ • ${vm.ratio.label} • ${fmt(vm.totalMs)}", color = Dim, fontSize = 12.sp)
                }
                2 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(progress = { vm.exportProgress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Blood, trackColor = Line)
                    Text("${(vm.exportProgress * 100).toInt()}%  Не закрывай приложение", color = Dim)
                }
                3 -> Text("Сохранено в Movies/GlitchBeat.", color = Bone)
                else -> Text(vm.exportMsg, color = Bone)
            }
        },
        confirmButton = {
            when (phase) {
                1 -> TextButton({ vm.startExport() }) { Text("Сохранить", color = Ember, fontWeight = FontWeight.Bold) }
                3 -> TextButton({
                    vm.exportUri?.let { u ->
                        val i = Intent(Intent.ACTION_SEND).apply { type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        ctx.startActivity(Intent.createChooser(i, "Поделиться"))
                    }
                }) { Icon(Icons.Default.Share, null, Modifier.size(16.dp), tint = Ember); Spacer(Modifier.width(6.dp)); Text("Поделиться", color = Ember, fontWeight = FontWeight.Bold) }
                else -> {}
            }
        },
        dismissButton = {
            if (phase == 2) TextButton({ vm.cancelExport() }) { Text("Отмена", color = Dim) }
            else TextButton({ vm.exportPhase = 0 }) { Text("Закрыть", color = Dim) }
        })
}
