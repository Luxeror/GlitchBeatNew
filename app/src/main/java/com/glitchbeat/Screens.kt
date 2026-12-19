package com.glitchbeat

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val allPerms: Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

// ───────────────────────── корень ─────────────────────────

@Composable
fun App(vm: Vm) {
    // тикер предпросмотра: подтягивает видео к музыке и обновляет таймлайн
    LaunchedEffect(Unit) {
        while (true) { vm.preview.tick(); kotlinx.coroutines.delay(if (vm.preview.playing) 16 else 120) }
    }
    BackHandler(enabled = vm.screen != Screen.HOME && !vm.busy) {
        when {
            vm.screen == Screen.MUSIC -> { if (vm.changingMusic) { vm.changingMusic = false; vm.screen = Screen.EDITOR } else vm.screen = Screen.HOME }
            vm.editing >= 0 -> vm.closeClip(false)
            else -> vm.leaveEditor()
        }
    }
    Box(Modifier.fillMaxSize().background(Ink)) {
        when (vm.screen) {
            Screen.HOME -> HomeScreen(vm)
            Screen.MUSIC -> MusicScreen(vm)
            Screen.EDITOR -> EditorScreen(vm)
        }
        if (vm.busy) BusyOverlay(vm)
        if (vm.exportPhase != 0) ExportDialog(vm)
    }
}

@Composable
private fun BusyOverlay(vm: Vm) {
    Box(Modifier.fillMaxSize().background(Color(0xE6080405)).pointerInput(Unit) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            androidx.compose.material3.CircularProgressIndicator(color = Blood)
            Text(vm.status, fontSize = 17.sp, fontFamily = Head, color = Bone)
            androidx.compose.material3.LinearProgressIndicator(progress = { vm.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                color = Blood, trackColor = Line)
        }
    }
}

// ───────────────────────── главная ─────────────────────────

@Composable
private fun HomeScreen(vm: Vm) {
    LaunchedEffect(Unit) { vm.refreshDevice() }
    Column(Modifier.fillMaxSize()) {
        Box {
            Drip(Modifier.fillMaxWidth(), barHeight = 8.dp, maxDrip = 40.dp)
            Text("GLITCHBEAT", Modifier.padding(start = 18.dp, top = 12.dp), fontFamily = Head, fontSize = 26.sp,
                letterSpacing = 4.sp, color = Bone, fontWeight = FontWeight.Black)
        }
        Box(Modifier.weight(1f)) { if (vm.homeTab == 0) MediaTab(vm) else EditsTab(vm) }
        Row(Modifier.fillMaxWidth().background(Panel)) {
            listOf("Медиа" to Icons.Default.VideoLibrary, "Монтажи" to Icons.Default.Movie).forEachIndexed { i, (n, ic) ->
                val sel = vm.homeTab == i
                Column(Modifier.weight(1f).clickable { vm.homeTab = i }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, n, tint = if (sel) Blood else Dim)
                    Text(n, color = if (sel) Bone else Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MediaTab(vm: Vm) {
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshDevice() }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addPickedFromFiles(it) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (vm.picked.isEmpty()) "Выбери видео для монтажа" else "Выбрано: ${vm.picked.size}",
                    Modifier.weight(1f), fontFamily = Head, fontSize = 18.sp, color = Bone)
                BChip("Файлы…", false, icon = Icons.Default.Folder) { docs.launch(arrayOf("video/*")) }
            }
            if (!vm.permVideo && vm.deviceVideos.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Нужен доступ к видео на телефоне", color = Dim, fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))
                    BButton("Разрешить доступ") { perm.launch(allPerms) }
                }
            } else if (vm.deviceVideos.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Видео не найдено", color = Dim) }
            } else {
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 90.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(vm.deviceVideos, key = { it.uri.toString() }) { v ->
                        val idx = vm.picked.indexOf(v.uri)
                        Box(Modifier.aspectRatio(1f).clickable { vm.togglePick(v.uri) }.then(
                            if (idx >= 0) Modifier.border(3.dp, Blood) else Modifier)) {
                            Poster(v.uri, Modifier.fillMaxSize())
                            if (v.durMs > 0) Text(fmt(v.durMs), Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                .background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp), fontSize = 11.sp, color = Bone)
                            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                                .background(if (idx >= 0) Blood else Color(0x66000000))
                                .border(1.5.dp, Bone, CircleShape), contentAlignment = Alignment.Center) {
                                if (idx >= 0) Text("${idx + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Bone)
                            }
                        }
                    }
                }
            }
        }
        if (vm.picked.isNotEmpty()) {
            BButton("Поехали  •  ${vm.picked.size}", Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(), icon = Icons.Default.Add) { vm.startNew() }
        }
    }
}

@Composable
private fun EditsTab(vm: Vm) {
    val df = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }
    if (vm.drafts.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Здесь будут твои монтажи", fontFamily = Head, fontSize = 22.sp, color = Bone)
            Spacer(Modifier.height(8.dp))
            Text("Выбери видео на вкладке «Медиа» — монтаж сохранится сам.", color = Dim, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            BButton("К медиа", ghost = true) { vm.homeTab = 0 }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(vm.drafts, key = { it.id }) { d ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel2).clickable { vm.openDraft(d.id) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (d.thumbUri != null) Thumb(d.thumbUri, d.thumbMs, Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
                else Box(Modifier.size(72.dp).background(Panel))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(d.title, fontFamily = Head, fontSize = 18.sp, color = Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${d.clips} клипов • ${fmt(d.totalMs)}", color = Dim, fontSize = 13.sp)
                    Text(df.format(Date(d.updated)), color = Dim, fontSize = 12.sp)
                }
                IconButton({ vm.deleteDraft(d.id) }) { Icon(Icons.Default.Delete, "Удалить", tint = Blood) }
            }
        }
    }
}

// ───────────────────────── выбор музыки ─────────────────────────

@Composable
private fun MusicScreen(vm: Vm) {
    var q by remember { mutableStateOf("") }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshDevice() }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.pickTrack(u) }
    LaunchedEffect(Unit) { vm.refreshDevice() }
    val list = remember(q, vm.tracks) {
        if (q.isBlank()) vm.tracks else vm.tracks.filter { it.title.contains(q, true) || it.artist.contains(q, true) }
    }
    Column(Modifier.fillMaxSize()) {
        Drip(Modifier.fillMaxWidth(), barHeight = 6.dp, maxDrip = 22.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (vm.changingMusic) { vm.changingMusic = false; vm.screen = Screen.EDITOR } else vm.screen = Screen.HOME }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Bone)
            }
            Text("Музыка", Modifier.weight(1f), fontFamily = Head, fontSize = 22.sp, color = Bone)
            BChip("Файл…", false, icon = Icons.Default.Folder) { file.launch(arrayOf("audio/*")) }
            Spacer(Modifier.width(12.dp))
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp), singleLine = true,
            placeholder = { Text("Поиск трека", color = Dim) }, leadingIcon = { Icon(Icons.Default.Search, null, tint = Dim) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blood, unfocusedBorderColor = Line, cursorColor = Blood,
                focusedTextColor = Bone, unfocusedTextColor = Bone))
        Spacer(Modifier.height(6.dp))
        if (!vm.permAudio && vm.tracks.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Нужен доступ к музыке на телефоне", color = Dim)
                Spacer(Modifier.height(12.dp))
                BButton("Разрешить доступ") { perm.launch(allPerms) }
            }
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Ничего не найдено", color = Dim) }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.uri.toString() }) { t ->
                    Row(Modifier.fillMaxWidth().clickable { vm.pickTrack(t.uri, t.title) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(Panel2), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.MusicNote, null, tint = Blood)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(t.title, color = Bone, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (t.artist.isNotEmpty()) Text(t.artist, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(fmt(t.durMs), color = Dim, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
