package com.glitchbeat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private enum class Tool(val label: String, val icon: ImageVector) {
    TRIM("Обрезка", Icons.Default.ContentCut),
    DURATION("Длина", Icons.Default.Timer),
    FILTER("Фильтр", Icons.Default.Palette),
    ADJUST("Цвет", Icons.Default.Brightness6),
    SPEED("Скорость", Icons.Default.Speed),
    VOLUME("Звук", Icons.Default.VolumeUp),
    FRAME("Кадр", Icons.Default.Crop),
    FLIP("Поворот", Icons.Default.Flip),
    FX("Эффект", Icons.Default.Bolt),
    MOTION("Движение", Icons.Default.AutoAwesome),
    TEXT("Текст", Icons.Default.Title)
}

/** Редактор клипа (аналог «Clip editor» в Quik): живой цикл клипа + панель инструмента + лента инструментов. */
@Composable
fun ClipEditor(vm: Vm) {
    var tool by remember { mutableStateOf(Tool.TRIM) }
    val i = vm.editing
    val c = vm.clips.getOrNull(i) ?: return
    Column(Modifier.fillMaxWidth().background(Panel)) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ vm.closeClip(false) }) { Text("Отмена", color = Dim) }
            Text("Клип ${i + 1}  •  ${tool.label}", Modifier.weight(1f), color = Bone, fontFamily = Head, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton({ resetTool(vm, tool, i, c) }) { Text("Сброс", color = Dim) }
            TextButton({ vm.closeClip(true) }) { Text("Готово", color = Ember, fontWeight = FontWeight.Black) }
        }
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            when (tool) {
                Tool.TRIM -> TrimTool(vm, i, c)
                Tool.DURATION -> DurationTool(vm, i, c)
                Tool.FILTER -> FilterTool(vm, i, c)
                Tool.ADJUST -> AdjustTool(vm, i, c)
                Tool.SPEED -> SpeedTool(vm, i, c)
                Tool.VOLUME -> VolumeTool(vm, i, c)
                Tool.FRAME -> FrameTool(vm, i, c)
                Tool.FLIP -> FlipTool(vm, i, c)
                Tool.FX -> FxTool(vm, i, c)
                Tool.MOTION -> MotionTool(vm, i, c)
                Tool.TEXT -> TextTool(vm, i, c)
            }
        }
        Row(Modifier.fillMaxWidth().background(Ink).horizontalScroll(rememberScrollState())) {
            Tool.values().forEach { t ->
                val sel = t == tool
                Column(Modifier.width(72.dp).clickable { tool = t }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon, t.label, tint = if (sel) Blood else Dim, modifier = Modifier.size(22.dp))
                    Text(t.label, color = if (sel) Bone else Dim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun resetTool(vm: Vm, t: Tool, i: Int, c: Clip) {
    when (t) {
        Tool.TRIM -> vm.setTrim(i, c.startMs, c.startMs + (c.baseMs * c.speed).toLong())
        Tool.DURATION -> vm.setDuration(i, 1f)
        Tool.FILTER -> vm.edit(i) { it.copy(grade = Grade()) }
        Tool.ADJUST -> vm.edit(i) { it.copy(adj = Adjust()) }
        Tool.SPEED -> vm.setSpeed(i, 1f)
        Tool.VOLUME -> vm.edit(i) { it.copy(vol = 1f) }
        Tool.FRAME -> vm.edit(i) { it.copy(fit = false, zoom = 1f, panX = 0f, panY = 0f) }
        Tool.FLIP -> vm.edit(i) { it.copy(flipH = false, flipV = false, rot = 0) }
        Tool.FX -> vm.edit(i) { it.copy(fx = it.fx.copy(type = FxType.NONE)) }
        Tool.MOTION -> vm.edit(i) { it.copy(motion = MotionPreset.NONE, motionStrength = 0.16f, fadeInMs = 0L, fadeOutMs = 0L) }
        Tool.TEXT -> vm.edit(i) { it.copy(overlay = null) }
    }
}

// ───────────────────────── инструменты ─────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrimTool(vm: Vm, i: Int, c: Clip) {
    val total = (if (c.srcMs > 0) c.srcMs else c.startMs + (c.lenMs * c.speed).toLong()) / 1000f
    var r by remember(i, c.startMs, c.lenMs, c.speed) {
        mutableStateOf((c.startMs / 1000f)..((c.startMs + c.lenMs * c.speed) / 1000f))
    }
    Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Фрагмент: %.1f – %.1f с из %.1f  •  в монтаже %.1f с".format(r.start, r.endInclusive, total, (r.endInclusive - r.start) / c.speed),
            color = Dim, fontSize = 12.sp)
        RangeSlider(r, { r = it }, valueRange = 0f..total.coerceAtLeast(1f),
            onValueChangeFinished = {
                val s = (r.start * 1000).toLong()
                var e = (r.endInclusive * 1000).toLong()
                if (e - s < 300) e = s + 300
                vm.setTrim(i, s, e)
            },
            colors = SliderDefaults.colors(thumbColor = Ember, activeTrackColor = Blood, inactiveTrackColor = Line))
        Text("Длина клипа в монтаже изменится — остальные склейки сдвинутся.", color = Dim, fontSize = 11.sp)
    }
}

@Composable
private fun DurationTool(vm: Vm, i: Int, c: Clip) {
    val ratio = c.lenMs.toFloat() / c.baseMs.coerceAtLeast(1)
    val beats = c.lenMs / vm.beatMs
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelBar("Сейчас %.1f с (≈ %.1f бита). Длина кратна биту — склейки остаются в ритме.".format(c.lenMs / 1000f, beats),
            "Ко всем", { vm.setDurationAll(durationFactor(ratio)) })
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Короткий" to 0.5f, "Обычный" to 1f, "Длинный" to 2f).forEach { (n, f) ->
                BChip(n, abs(ratio - f) < 0.2f) { vm.setDuration(i, f) }
            }
        }
    }
}

private fun durationFactor(ratio: Float) = listOf(0.5f, 1f, 2f).minByOrNull { abs(it - ratio) } ?: 1f

@Composable
private fun FilterTool(vm: Vm, i: Int, c: Clip) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PanelBar("Фильтр клипа", "К теме", { vm.unlockThemeOverrides(i) }, "Ко всем", { vm.applyFilter(c.grade) })
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Grade.presets.toList()) { (n, g) ->
                val sel = c.grade == g
                Column(Modifier.width(72.dp).clickable { vm.edit(i) { it.copy(grade = g) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(72.dp, 84.dp).clip(RoundedCornerShape(8.dp)).border(if (sel) 2.dp else 1.dp, if (sel) Blood else Line, RoundedCornerShape(8.dp))) {
                        Thumb(c.uri, c.startMs, Modifier.size(72.dp, 84.dp), g)
                    }
                    Text(n, fontSize = 10.sp, color = if (sel) Bone else Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AdjustTool(vm: Vm, i: Int, c: Clip) {
    val a = c.adj
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        PanelBar("Коррекция", "Авто", { vm.edit(i) { it.copy(adj = Adjust.auto) } }, "Ко всем", { vm.editAll { it.copy(adj = a) } })
        LabeledSlider("Экспозиция", a.exp, -0.3f..0.3f) { v -> vm.edit(i) { it.copy(adj = a.copy(exp = v)) } }
        LabeledSlider("Контраст", a.con, 0.7f..1.4f) { v -> vm.edit(i) { it.copy(adj = a.copy(con = v)) } }
        LabeledSlider("Света", a.hi, -1f..1f) { v -> vm.edit(i) { it.copy(adj = a.copy(hi = v)) } }
        LabeledSlider("Тени", a.sh, -1f..1f) { v -> vm.edit(i) { it.copy(adj = a.copy(sh = v)) } }
        LabeledSlider("Температура", a.temp, -1f..1f) { v -> vm.edit(i) { it.copy(adj = a.copy(temp = v)) } }
        LabeledSlider("Насыщенность", a.vib, -1f..1f) { v -> vm.edit(i) { it.copy(adj = a.copy(vib = v)) } }
    }
}

@Composable
private fun SpeedTool(vm: Vm, i: Int, c: Clip) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelBar("Скорость клипа. Звук оригинала при скорости ≠ 1× отключается.")
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 3f, 4f).forEach { s ->
                BChip(if (s == 1f) "1×" else "${s}×".replace(".0×", "×"), c.speed == s) { vm.setSpeed(i, s) }
            }
        }
        if (c.speed < 1f) Text("Замедление берёт меньше исходника — картинка может быть рваной на коротких видео.", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

@Composable
private fun VolumeTool(vm: Vm, i: Int, c: Clip) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelBar("Звук этого клипа", "Ко всем", { vm.editAll { it.copy(vol = c.vol) } })
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BChip("Выкл", c.vol == 0f) { vm.edit(i) { it.copy(vol = 0f) } }
            BChip("Обычный", c.vol == 1f) { vm.edit(i) { it.copy(vol = 1f) } }
            BChip("Усилить", c.vol > 1f) { vm.edit(i) { it.copy(vol = 1.5f) } }
        }
        if (vm.origGain < 0.05f) Text("Сейчас оригинальный звук выключен глобально — включи «Микс» на вкладке «Музыка».",
            color = Ember, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
    }
}

@Composable
private fun FrameTool(vm: Vm, i: Int, c: Clip) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PanelBar("Кадрирование")
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BChip("Заполнить", !c.fit) { vm.edit(i) { it.copy(fit = false) } }
            BChip("Вписать", c.fit) { vm.edit(i) { it.copy(fit = true) } }
        }
        LabeledSlider("Зум", c.zoom, 1f..3f) { v -> vm.edit(i) { it.copy(zoom = v) } }
        LabeledSlider("Сдвиг ←→", c.panX, -1f..1f) { v -> vm.edit(i) { it.copy(panX = v) } }
        LabeledSlider("Сдвиг ↑↓", c.panY, -1f..1f) { v -> vm.edit(i) { it.copy(panY = v) } }
    }
}

@Composable
private fun FlipTool(vm: Vm, i: Int, c: Clip) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelBar("Отражение и поворот")
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BChip("Отразить ↔", c.flipH, icon = Icons.Default.Flip) { vm.edit(i) { it.copy(flipH = !it.flipH) } }
            BChip("Отразить ↕", c.flipV, icon = Icons.Default.Flip) { vm.edit(i) { it.copy(flipV = !it.flipV) } }
        }
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BButton("Повернуть 90°", icon = Icons.Default.RotateRight, ghost = true) { vm.edit(i) { it.copy(rot = (it.rot + 1) % 4) } }
            Text("${c.rot * 90}°", color = Dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun FxTool(vm: Vm, i: Int, c: Clip) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PanelBar("Эффект на бите", "К теме", { vm.unlockThemeOverrides(i) }, "Ко всем", { vm.editAll { it.copy(fx = c.fx) } })
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FxType.values().forEach { ft -> BChip(ft.title(), c.fx.type == ft) { vm.edit(i) { it.copy(fx = it.fx.copy(type = ft, strength = if (ft != FxType.NONE && it.fx.strength < 0.3f) 0.8f else it.fx.strength)) } } }
        }
        if (c.fx.type != FxType.NONE) LabeledSlider("Сила", c.fx.strength, 0.2f..1f) { v -> vm.edit(i) { it.copy(fx = it.fx.copy(strength = v)) } }
    }
}

private val swatches = listOf(0xFFF2E6E1, 0xFFD7141F, 0xFFFF4D4D, 0xFFFFFFFF, 0xFFFFEB3B, 0xFF40C4FF, 0xFF000000)
private val stickers = listOf("🩸", "💀", "🔥", "⚡", "👁️", "🖤", "🕷️", "☠️")
private val graphicOverlays = listOf(
    "01_film_grain.png" to "Зерно",
    "02_35mm_dust.png" to "Пыль 35мм",
    "03_film_scratches.png" to "Царапины",
    "04_vertical_scratches.png" to "Вертикальные царапины",
    "05_amber_leak.png" to "Тёплый засвет",
    "06_cyan_leak.png" to "Холодный засвет",
    "07_film_burn.png" to "Горение плёнки",
    "08_golden_bokeh.png" to "Золотое боке",
    "09_blue_bokeh.png" to "Синее боке",
    "10_rain.png" to "Дождь",
    "11_snow.png" to "Снег",
    "12_embers.png" to "Угли",
    "13_sparks.png" to "Искры",
    "14_neon_haze.png" to "Неоновая дымка",
    "15_vhs_tracking.png" to "VHS помехи",
    "16_scanlines.png" to "Сканлайны",
    "17_rgb_glitch.png" to "RGB разрыв",
    "18_prism.png" to "Призма",
    "19_smoke.png" to "Дым",
    "20_lens_flare.png" to "Блик объектива",
    "21_halftone.png" to "Растр",
    "22_analog_frame.png" to "Кинокадр",
    "23_magnetic_noise.png" to "Магнитный шум",
    "24_chromatic_dust.png" to "Цветная пыль"
)

@Composable
private fun MotionTool(vm: Vm, i: Int, c: Clip) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        PanelBar("Камера: ${c.motion.label}", "Ко всем", {
            vm.editAll { it.copy(motion = c.motion, motionStrength = c.motionStrength, fadeInMs = c.fadeInMs, fadeOutMs = c.fadeOutMs) }
        })
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            MotionPreset.values().forEach { preset ->
                BChip(preset.label, c.motion == preset) { vm.edit(i) { it.copy(motion = preset) } }
            }
        }
        LabeledSlider("Сила движения", c.motionStrength, 0f..0.4f) { value ->
            vm.edit(i) { it.copy(motionStrength = value) }
        }
        LabeledSlider("Плавный вход", c.fadeInMs / 1000f, 0f..2f) { value ->
            vm.edit(i) { it.copy(fadeInMs = (value * 1000f).toLong()) }
        }
        LabeledSlider("Плавный выход", c.fadeOutMs / 1000f, 0f..2f) { value ->
            vm.edit(i) { it.copy(fadeOutMs = (value * 1000f).toLong()) }
        }
        Text(
            "Движение синхронизировано с длительностью клипа. «Пульс в бит» следует BPM трека.",
            Modifier.padding(horizontal = 14.dp), color = Dim, fontSize = 11.sp
        )
    }
}

@Composable
private fun TextTool(vm: Vm, i: Int, c: Clip) {
    val ov = c.overlay
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ov == null) {
            PanelBar("Добавь текст на клип")
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BChip("+ Титр", false) { vm.edit(i) { it.copy(overlay = Overlay(OvKind.TITLE, "ТВОЙ ТИТР", vm.titleFont)) } }
                BChip("+ Подпись", false) { vm.edit(i) { it.copy(overlay = Overlay(OvKind.CAPTION, "Подпись", vm.titleFont)) } }
                BChip("+ Стикер", false) { vm.edit(i) { it.copy(overlay = Overlay(OvKind.STICKER, "🩸", vm.titleFont)) } }
            }
            PanelBar("24 полноразмерных графических слоя")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                graphicOverlays.forEach { (asset, label) ->
                    BChip(label, false) {
                        vm.edit(i) { it.copy(overlay = Overlay(OvKind.IMAGE, "", asset = asset)) }
                    }
                }
            }
        } else {
            PanelBar(when (ov.kind) {
                OvKind.TITLE -> "Титр"; OvKind.CAPTION -> "Подпись"; OvKind.STICKER -> "Стикер"; OvKind.IMAGE -> "Графический слой"
            }, "Убрать", { vm.edit(i) { it.copy(overlay = null) } })
            if (ov.kind == OvKind.IMAGE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Выбранный слой: ${graphicOverlays.firstOrNull { it.first == ov.asset }?.second ?: ov.asset}",
                        Modifier.padding(horizontal = 14.dp), color = Dim, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        graphicOverlays.forEach { (asset, label) ->
                            BChip(label, ov.asset == asset) { vm.edit(i) { it.copy(overlay = ov.copy(asset = asset)) } }
                        }
                    }
                }
            } else if (ov.kind == OvKind.STICKER) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stickers.forEach { s -> BChip(s, ov.text == s) { vm.edit(i) { it.copy(overlay = ov.copy(text = s)) } } }
                }
            } else {
                OutlinedTextField(ov.text, { s -> vm.edit(i) { it.copy(overlay = ov.copy(text = s)) } }, Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    singleLine = true, placeholder = { Text("Текст", color = Dim) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blood, unfocusedBorderColor = Line, cursorColor = Blood, focusedTextColor = Bone, unfocusedTextColor = Bone))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fonts.names.forEachIndexed { fi, n -> BChip(n, ov.font == fi) { vm.edit(i) { it.copy(overlay = ov.copy(font = fi)) } } }
                }
                Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    swatches.forEach { col ->
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(col))
                            .border(if (ov.color == col) 3.dp else 1.dp, if (ov.color == col) Ember else Line, CircleShape)
                            .clickable { vm.edit(i) { it.copy(overlay = ov.copy(color = col)) } })
                    }
                }
            }
        }
    }
}
