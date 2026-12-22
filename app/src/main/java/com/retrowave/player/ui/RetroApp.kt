package com.retrowave.player.ui

import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import com.retrowave.player.R
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import android.app.Activity
import com.retrowave.player.EQ_BANDS
import com.retrowave.player.EQ_MAX_DB
import com.retrowave.player.EXTERNAL_PREFIX
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import coil.compose.AsyncImage
import com.retrowave.player.CoverCache
import com.retrowave.player.MainViewModel
import com.retrowave.player.Screen
import com.retrowave.player.SortKey
import com.retrowave.player.SoundStyle
import com.retrowave.player.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

// =====================================================================================
// Корень приложения
// =====================================================================================

@UnstableApi
@Composable
fun RetroApp(vm: MainViewModel) {
    val ctx = LocalContext.current
    val pal = LocalPal.current

    val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        vm.onPermission(ok)
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.pickBackground(uri)
    }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.onDeleteResult(r.resultCode == Activity.RESULT_OK)
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.deleteNow() else vm.message = "Нет разрешения на удаление"
    }
    LaunchedEffect(vm.deleteSender) {
        val sender = vm.deleteSender
        if (sender != null) {
            vm.onDeleteSenderLaunched()
            deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(ctx, audioPerm) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.onPermission(true)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            audioLauncher.launch(audioPerm)
        }
    }

    LaunchedEffect(vm.message) {
        val m = vm.message
        if (m != null) {
            delay(2500)
            if (vm.message == m) vm.message = null
        }
    }

    BackHandler(enabled = vm.screen != Screen.HOME || vm.selectMode || vm.searchOpen) { vm.back() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pal.bg1, pal.bg2))),
    ) {
        val bg = vm.bgPath
        if (bg != null) {
            AsyncImage(
                model = File(bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background((if (pal.dark) Color.Black else Color.White).copy(alpha = vm.dim)),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) {
            when (vm.screen) {
                Screen.HOME -> HomeScreen(vm) { audioLauncher.launch(audioPerm) }
                Screen.PLAYER -> PlayerScreen(vm)
                Screen.HISTORY -> HistoryScreen(vm)
                Screen.HIDDEN -> HiddenScreen(vm)
                Screen.CUTS -> CutsScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm) { bgLauncher.launch("image/*") }
                Screen.PLAYLIST -> PlaylistScreen(vm)
                Screen.TOP -> TopScreen(vm)
                Screen.FOLDER -> FolderScreen(vm)
            }

            val msg = vm.message
            if (msg != null) {
                Text(
                    msg,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xDD000000))
                        .clickable { vm.message = null }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }

        if (vm.pendingIds != null) PlaylistPicker(vm)

        vm.confirmDelete?.let { t ->
            AlertDialog(
                onDismissRequest = { vm.dismissDelete() },
                containerColor = pal.menu,
                title = { Text("Удалить с телефона?", color = pal.text) },
                text = { Text("Файл «${t.title}» будет удалён без возможности восстановления.", color = pal.text) },
                confirmButton = {
                    TextButton(onClick = {
                        val write = Manifest.permission.WRITE_EXTERNAL_STORAGE
                        if (Build.VERSION.SDK_INT <= 28 &&
                            ContextCompat.checkSelfPermission(ctx, write) != PackageManager.PERMISSION_GRANTED
                        ) {
                            vm.dismissDelete()
                            writeLauncher.launch(write)
                        } else {
                            vm.deleteNow()
                        }
                    }) { Text("Удалить", color = pal.accent) }
                },
                dismissButton = { TextButton(onClick = { vm.dismissDelete() }) { Text("Отмена", color = pal.muted) } },
            )
        }
    }
}

// =====================================================================================
// Общие элементы
// =====================================================================================

@Composable
private fun IconBtn(kind: Ic, size: Dp = 44.dp, tint: Color? = null, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        RIcon(kind, tint ?: pal.icon, 26.dp)
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    val pal = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBtn(Ic.BACK, onClick = onBack)
        Text(
            title,
            color = pal.text,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        actions()
    }
}

@Composable
private fun Cover(t: Track?, modifier: Modifier, radius: Dp = 16.dp, px: Int = 200) {
    val pal = LocalPal.current
    val ctx = LocalContext.current.applicationContext
    val uri = t?.url
    val bmp by produceState<Bitmap?>(
        initialValue = if (uri != null) CoverCache.peek(uri, px) else null,
        uri,
        px,
    ) {
        value = if (uri != null) CoverCache.peek(uri, px) else null
        if (uri != null && value == null) value = CoverCache.load(ctx, uri, px)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(Brush.linearGradient(listOf(pal.accent.copy(alpha = 0.55f), Color(0xFFB026D8)))),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.knight_cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun CenterText(text: String, content: @Composable () -> Unit = {}) {
    val pal = LocalPal.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = pal.muted, textAlign = TextAlign.Center, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) pal.accent else pal.panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(text, color = if (selected) pal.onAccent else pal.text, fontSize = 14.sp)
    }
}

@Composable
private fun ColorRow(colors: List<Color?>, selectedIndex: Int, onPick: (Int) -> Unit) {
    val pal = LocalPal.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        colors.forEachIndexed { i, col ->
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(col ?: pal.panel)
                    .border(if (i == selectedIndex) 3.dp else 1.dp, if (i == selectedIndex) pal.text else pal.muted, CircleShape)
                    .clickable { onPick(i) },
                contentAlignment = Alignment.Center,
            ) {
                if (col == null) Text("A", color = pal.text, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SelectDot(on: Boolean) {
    val pal = LocalPal.current
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (on) pal.accent else Color.Transparent)
            .border(2.dp, if (on) pal.accent else pal.muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) RIcon(Ic.CHECK, pal.onAccent, 16.dp)
    }
}

@Composable
private fun TrackRow(
    vm: MainViewModel,
    t: Track,
    onClick: () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
    info: String? = null,
) {
    val pal = LocalPal.current
    val playing = vm.current?.id == t.id
    var open by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.selectMode) {
            SelectDot(t.id in vm.selected)
            Spacer(Modifier.width(12.dp))
        }
        Cover(t, Modifier.size(68.dp), 16.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title,
                color = if (playing) pal.accent else pal.text,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (info != null) "$info  ·  " else "${fmt(t.durationSec * 1000L)}  ·  ") + t.artist,
                color = pal.muted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (menu.isNotEmpty() && !vm.selectMode) {
            Box {
                IconBtn(Ic.MORE) { open = true }
                if (open) {
                    DropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                        menu.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                open = false
                                action()
                            })
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

// =====================================================================================
// Главный экран
// =====================================================================================

@UnstableApi
@Composable
private fun HomeScreen(vm: MainViewModel, onGrant: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        HomeTopBar(vm)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (vm.tab) {
                0 -> TracksTab(vm, onGrant)
                1 -> PlaylistsTab(vm)
                else -> FoldersTab(vm)
            }
        }
        vm.current?.let { MiniPlayer(vm, it) }
        BottomTabs(vm)
    }
}

@Composable
private fun HomeTopBar(vm: MainViewModel) {
    val pal = LocalPal.current
    val focus = LocalFocusManager.current
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            vm.selectMode -> {
                IconBtn(Ic.CLOSE) { vm.exitSelect() }
                Text(
                    "Выбрано: ${vm.selected.size}",
                    color = pal.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                IconBtn(Ic.CHECKBOX) { vm.selectAllVisible() }
                IconBtn(Ic.PLUS) { vm.askPlaylist(vm.selected.toList()) }
                IconBtn(Ic.EYE_OFF) { vm.hideSelected() }
            }
            vm.searchOpen -> {
                IconBtn(Ic.BACK) { vm.closeSearch() }
                Box(
                    Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    if (vm.query.isEmpty()) Text("Поиск по телефону", color = pal.muted, fontSize = 17.sp)
                    BasicTextField(
                        value = vm.query,
                        onValueChange = { vm.query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = pal.text, fontSize = 17.sp),
                        cursorBrush = SolidColor(pal.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (vm.query.isNotEmpty()) IconBtn(Ic.CLOSE) { vm.query = "" }
            }
            else -> {
                Text(
                    when (vm.tab) {
                        0 -> "KnightWave"
                        1 -> "Плейлисты"
                        else -> "Папки"
                    },
                    color = pal.accent,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                )
                if (vm.tab == 0) {
                    IconBtn(Ic.SEARCH) { vm.openSearch() }
                    IconBtn(Ic.CLOCK) { vm.go(Screen.HISTORY) }
                    IconBtn(Ic.CHECKBOX) { vm.toggleSelectMode() }
                }
                Box {
                    IconBtn(Ic.MORE) { menu = true }
                    DropdownMenu(
                        expanded = menu,
                        onDismissRequest = {
                            menu = false
                            sortMenu = false
                        },
                    ) {
                        if (sortMenu) {
                            SortKey.entries.forEach { k ->
                                DropdownMenuItem(
                                    text = { Text(k.label) },
                                    trailingIcon = {
                                        if (vm.sortKey == k) {
                                            Text(if (vm.sortAsc) "↑" else "↓", color = pal.accent, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    onClick = { vm.chooseSort(k) },
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { RIcon(Ic.BACK, pal.icon) },
                                text = { Text("Назад") },
                                onClick = { sortMenu = false },
                            )
                        } else {
                            MenuRow(Ic.SORT, "Сортировка", { Text("▸", color = pal.muted) }) { sortMenu = true }
                            MenuRow(Ic.REFRESH, "Обновление") {
                                menu = false
                                vm.reload()
                            }
                            MenuRow(Ic.MOON, "Тёмный режим", { Checkbox(checked = vm.dark, onCheckedChange = null) }) {
                                vm.toggleDark()
                            }
                            MenuRow(Ic.CUT, "Список вырезов") {
                                menu = false
                                vm.go(Screen.CUTS)
                            }
                            MenuRow(Ic.EYE_OFF, "Скрытый список") {
                                menu = false
                                vm.go(Screen.HIDDEN)
                            }
                            MenuRow(Ic.GEAR, "Настройка") {
                                menu = false
                                vm.go(Screen.SETTINGS)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: Ic, label: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val pal = LocalPal.current
    DropdownMenuItem(
        leadingIcon = { RIcon(icon, pal.icon) },
        text = { Text(label, fontSize = 17.sp) },
        trailingIcon = trailing,
        onClick = onClick,
    )
}

@Composable
private fun TracksTab(vm: MainViewModel, onGrant: () -> Unit) {
    val pal = LocalPal.current
    val list = vm.visible
    when {
        !vm.hasPermission -> CenterText("Нужен доступ к музыке на телефоне") {
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent),
            ) { Text("Разрешить доступ") }
        }
        vm.loading && vm.allTracks.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = pal.accent)
        }
        list.isEmpty() -> CenterText(if (vm.searchOpen && vm.query.isNotBlank()) "Ничего не найдено" else "Музыка на телефоне не найдена")
        else -> {
            val state = vm.listState
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = state,
                ) {
                    itemsIndexed(list, key = { _, t -> t.id }) { index, t ->
                        TrackRow(
                            vm, t,
                            onClick = { if (vm.selectMode) vm.toggleSelected(t.id) else vm.play(list, index) },
                            menu = listOf(
                                "В плейлист" to { vm.askPlaylist(listOf(t.id)) },
                                "Скрыть" to { vm.hideTracks(listOf(t.id)) },
                                "Поделиться" to { vm.share(t) },
                                "Удалить с телефона" to { vm.askDelete(t) },
                            ),
                        )
                    }
                }
                FastScrollThumb(state, list.size) { i ->
                    val t = list.getOrNull(i)
                    when {
                        t == null -> ""
                        vm.sortKey == SortKey.TITLE -> t.title.take(1).uppercase()
                        vm.sortKey == SortKey.ARTIST -> t.artist.take(1).uppercase()
                        else -> "${i + 1}"
                    }
                }
            }
        }
    }
}

/** Ползунок быстрой прокрутки: тяните его вверх и вниз по краю списка. */
@Composable
private fun BoxScope.FastScrollThumb(state: LazyListState, count: Int, label: (Int) -> String) {
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackH by remember { mutableIntStateOf(0) }
    val thumbH = with(density) { 64.dp.toPx() }

    if (count < 12) return

    val scrollFraction by remember {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
            val maxIndex = (state.layoutInfo.totalItemsCount - visible).coerceAtLeast(1)
            (state.firstVisibleItemIndex.toFloat() / maxIndex).coerceIn(0f, 1f)
        }
    }
    val fraction = if (dragging) dragFraction else scrollFraction
    val active = dragging || state.isScrollInProgress
    val travel = (trackH - thumbH).coerceAtLeast(1f)

    fun jump(y: Float) {
        dragFraction = ((y - thumbH / 2f) / travel).coerceIn(0f, 1f)
        val target = (dragFraction * (count - 1)).toInt().coerceIn(0, count - 1)
        scope.launch { state.scrollToItem(target) }
    }

    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(16.dp)
            .onSizeChanged { trackH = it.height }
            .pointerInput(count) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        jump(offset.y)
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    change.consume()
                    jump(change.position.y)
                }
            },
    ) {
        Box(
            Modifier
                .offset { IntOffset(0, (fraction * travel).toInt()) }
                .align(Alignment.TopEnd)
                .padding(end = 2.dp)
                .width(if (dragging) 10.dp else 6.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(pal.accent.copy(alpha = if (active) 1f else 0.45f)),
        )
        if (dragging) {
            val idx = (dragFraction * (count - 1)).toInt().coerceIn(0, count - 1)
            Box(
                Modifier
                    .offset { IntOffset(-with(density) { 56.dp.roundToPx() }, (fraction * travel).toInt()) }
                    .align(Alignment.TopEnd)
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(pal.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(idx), color = pal.onAccent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        }
    }
}

@Composable
private fun PlaylistsTab(vm: MainViewModel) {
    val pal = LocalPal.current
    var newDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { newDialog = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(pal.panel),
                contentAlignment = Alignment.Center,
            ) { RIcon(Ic.PLUS, pal.accent, 28.dp) }
            Spacer(Modifier.width(16.dp))
            Text("Новый плейлист", color = pal.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { vm.go(Screen.TOP) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(pal.panel),
                contentAlignment = Alignment.Center,
            ) { RIcon(Ic.CLOCK, pal.accent, 28.dp) }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Часто слушаю", color = pal.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Треков: ${vm.topTracks().size}", color = pal.muted, fontSize = 14.sp)
            }
        }
        if (vm.playlists.isEmpty()) {
            CenterText("Плейлистов пока нет.\nВыберите треки (иконка с галочкой вверху) и добавьте их в плейлист.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(vm.playlists, key = { it.name }) { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.openPlaylist(p.name) }
                            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(pal.panel),
                            contentAlignment = Alignment.Center,
                        ) { RIcon(Ic.PLAYLIST, pal.accent, 28.dp) }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Треков: ${p.ids.size}", color = pal.muted, fontSize = 14.sp)
                        }
                        IconBtn(Ic.TRASH) { vm.deletePlaylist(p.name) }
                    }
                }
            }
        }
    }

    if (newDialog) {
        AlertDialog(
            onDismissRequest = { newDialog = false },
            containerColor = pal.menu,
            title = { Text("Новый плейлист", color = pal.text) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Название") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.addToPlaylist(name, emptyList())
                    name = ""
                    newDialog = false
                }) { Text("Создать", color = pal.accent) }
            },
            dismissButton = { TextButton(onClick = { newDialog = false }) { Text("Отмена", color = pal.muted) } },
        )
    }
}

@Composable
private fun FoldersTab(vm: MainViewModel) {
    val pal = LocalPal.current
    if (vm.folders.isEmpty()) {
        CenterText("Папки с музыкой не найдены")
        return
    }
    val counts = vm.allTracks.groupingBy { it.folder }.eachCount()
    LazyColumn(Modifier.fillMaxSize()) {
        items(vm.folders, key = { it }) { f ->
            val off = f in vm.excluded
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.openFolder(f) }
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RIcon(Ic.FOLDER, if (off) pal.muted else pal.accent, 32.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        f.trimEnd('/').substringAfterLast('/'),
                        color = if (off) pal.muted else pal.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Треков: ${counts[f] ?: 0}" + if (off) "  ·  исключена" else "",
                        color = pal.muted,
                        fontSize = 14.sp,
                    )
                }
                IconBtn(if (off) Ic.EYE_OFF else Ic.EYE) { vm.toggleFolder(f) }
            }
        }
    }
}

@Composable
private fun FolderScreen(vm: MainViewModel) {
    val pal = LocalPal.current
    val tracks = vm.folderTracks()
    // Играем только то, что не скрыто.
    val visible = tracks.filter { it.id !in vm.hidden }
    Column(Modifier.fillMaxSize()) {
        TopBar(vm.openedFolder.trimEnd('/').substringAfterLast('/'), onBack = { vm.go(Screen.HOME) })
        if (vm.openedFolder in vm.excluded) {
            Text(
                "Вся папка исключена из списка треков. Вернуть её можно глазом в списке папок.",
                color = pal.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(tracks, key = { it.id }) { t ->
                val off = t.id in vm.hidden
                val play = { if (!off) vm.play(visible, visible.indexOfFirst { it.id == t.id }) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { play() }
                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(t, Modifier.size(48.dp).alpha(if (off) 0.4f else 1f), 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            t.title,
                            color = if (off) pal.muted else pal.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (off) "Скрыт" else t.artist,
                            color = pal.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconBtn(if (off) Ic.EYE_OFF else Ic.EYE) { vm.toggleHidden(t.id) }
                }
            }
        }
        vm.current?.let { MiniPlayer(vm, it) }
    }
}

@Composable
private fun MiniPlayer(vm: MainViewModel, t: Track) {
    val pal = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(pal.panel)
            .clickable { vm.go(Screen.PLAYER) }
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(t, Modifier.size(48.dp), 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn(Ic.PREV, 40.dp) { vm.previous() }
        IconBtn(if (vm.isPlaying) Ic.PAUSE else Ic.PLAY, 40.dp) { vm.togglePlay() }
        IconBtn(Ic.NEXT, 40.dp) { vm.next() }
        IconBtn(Ic.QUEUE, 40.dp) { vm.go(Screen.PLAYER) }
    }
}

@Composable
private fun BottomTabs(vm: MainViewModel) {
    val pal = LocalPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        listOf(Ic.NOTE to "Треки", Ic.PLAYLIST to "Плейлисты", Ic.FOLDER to "Папки").forEachIndexed { i, (ic, label) ->
            val on = vm.tab == i
            Column(
                Modifier
                    .weight(1f)
                    .clickable {
                        vm.tab = i
                        if (vm.selectMode) vm.exitSelect()
                        if (vm.searchOpen) vm.closeSearch()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                RIcon(ic, if (on) pal.accent else pal.muted, 28.dp)
                Text(label, color = if (on) pal.accent else pal.muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(if (on) pal.accent else pal.muted.copy(alpha = 0.3f)),
                )
            }
        }
    }
}

// =====================================================================================
// Полноэкранный плеер со стилями звука
// =====================================================================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerScreen(vm: MainViewModel) {
    val pal = LocalPal.current
    val ctx = LocalContext.current
    val t = vm.current
    var stylesOpen by remember { mutableStateOf(false) }
    var queueOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var eqOpen by remember { mutableStateOf(false) }
    val external = t?.id?.startsWith(EXTERNAL_PREFIX) == true

    Column(Modifier.fillMaxSize()) {
        TopBar("", onBack = { vm.go(Screen.HOME) }) {
            IconBtn(Ic.SEARCH) {
                vm.go(Screen.HOME)
                vm.openSearch()
            }
            IconBtn(Ic.VOLUME) {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            }
            IconBtn(Ic.KNIGHT) { stylesOpen = true }
            Box {
                IconBtn(Ic.MORE) { moreOpen = true }
                if (moreOpen && t != null) {
                    DropdownMenu(expanded = true, onDismissRequest = { moreOpen = false }) {
                        DropdownMenuItem(text = { Text("Эквалайзер") }, onClick = {
                            moreOpen = false
                            eqOpen = true
                        })
                        DropdownMenuItem(text = { Text("Поделиться") }, onClick = {
                            moreOpen = false
                            vm.share(t)
                        })
                        if (!external) {
                            DropdownMenuItem(text = { Text("В плейлист") }, onClick = {
                                moreOpen = false
                                vm.askPlaylist(listOf(t.id))
                            })
                            DropdownMenuItem(text = { Text("Скрыть трек") }, onClick = {
                                moreOpen = false
                                vm.hideTracks(listOf(t.id))
                            })
                            DropdownMenuItem(text = { Text("Удалить с телефона") }, onClick = {
                                moreOpen = false
                                vm.askDelete(t)
                            })
                        }
                    }
                }
            }
        }
        if (eqOpen) EqualizerDialog(vm) { eqOpen = false }
        if (stylesOpen) {
            StylesDialog(
                vm,
                onEqualizer = {
                    stylesOpen = false
                    eqOpen = true
                },
                onClose = { stylesOpen = false },
            )
        }
        if (queueOpen) QueueDialog(vm) { queueOpen = false }

        if (t == null) {
            CenterText("Выберите трек в списке")
            return@Column
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Обложка занимает всё свободное место между верхней панелью и названием,
            // поэтому кнопки управления оказываются внизу экрана.
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                val side = if (maxWidth * 0.82f < maxHeight) maxWidth * 0.82f else maxHeight
                Cover(t, Modifier.size(side), 28.dp, 600)
            }
            Text(
                t.title,
                color = pal.text,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(),
            )
            Text(t.artist, color = pal.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (vm.style != SoundStyle.ORIGINAL) {
                Spacer(Modifier.height(10.dp))
                Chip("${vm.style.icon} ${vm.style.title}", true) { stylesOpen = true }
            }

            Spacer(Modifier.height(18.dp))
            val fav = vm.isFavorite(t.id)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!external) IconBtn(Ic.PLUS, 52.dp) { vm.askPlaylist(listOf(t.id)) }
                if (!external) {
                    val toggle = { vm.toggleFavorite(t.id) }
                    IconButton(onClick = { toggle() }, modifier = Modifier.size(64.dp)) {
                        Image(
                            painter = painterResource(if (fav) R.drawable.knight_fav_on else R.drawable.knight_fav_off),
                            contentDescription = if (fav) "Убрать из избранного" else "В избранное",
                            modifier = Modifier.size(56.dp),
                        )
                    }
                }
                IconBtn(Ic.QUEUE, 52.dp) { queueOpen = true }
            }

            var dragging by remember { mutableStateOf<Float?>(null) }
            val dur = vm.durationMs.coerceAtLeast(1L)
            val frac = dragging ?: (vm.positionMs.toFloat() / dur).coerceIn(0f, 1f)

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt((frac * dur).toLong()), color = pal.text, fontSize = 16.sp)
                Text(fmt(vm.durationMs), color = pal.text, fontSize = 16.sp)
            }
            SeekBar(
                value = frac,
                accent = pal.accent,
                onChange = { dragging = it },
                onFinished = {
                    dragging?.let { vm.seekTo((it * dur).toLong()) }
                    dragging = null
                },
            )

            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBtn(Ic.SHUFFLE, 48.dp, if (vm.shuffle) pal.accent else null) { vm.toggleShuffle() }
                IconBtn(Ic.PREV, 56.dp) { vm.previous() }
                Box(
                    Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(pal.accent)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    RIcon(if (vm.isPlaying) Ic.PAUSE else Ic.PLAY, pal.onAccent, 28.dp)
                }
                IconBtn(Ic.NEXT, 56.dp) { vm.next() }
                IconBtn(
                    if (vm.repeatOne) Ic.REPEAT_ONE else Ic.ORDER,
                    48.dp,
                    if (vm.repeatOne) pal.accent else null,
                ) { vm.toggleRepeatOne() }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

/** Текущая очередь воспроизведения: нажмите на трек, чтобы перейти к нему. */
@Composable
private fun QueueDialog(vm: MainViewModel, onClose: () -> Unit) {
    val pal = LocalPal.current
    val q = vm.queueTracks()
    val start = q.indexOfFirst { it.id == vm.current?.id }.coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.menu,
        title = { Text("Очередь (${q.size})", color = pal.text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp), state = state) {
                itemsIndexed(q) { i, tr ->
                    val on = tr.id == vm.current?.id
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.playQueueIndex(i) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            tr.title,
                            color = if (on) pal.accent else pal.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(tr.artist, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово", color = pal.accent) } },
    )
}

/** Окно выбора стиля звука: открывается кнопкой-эквалайзером в верхней панели плеера. */
@Composable
private fun StylesDialog(vm: MainViewModel, onEqualizer: () -> Unit, onClose: () -> Unit) {
    val pal = LocalPal.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.menu,
        title = { Text("Стиль звука", color = pal.text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onEqualizer)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("🎚", fontSize = 24.sp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Эквалайзер", color = pal.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("5 полос, ручная настройка", color = pal.muted, fontSize = 12.sp)
                        }
                    }
                }
                items(SoundStyle.entries.toList()) { s ->
                    val on = vm.style == s
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) pal.accent.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { vm.selectStyle(s) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.icon, fontSize = 24.sp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.title,
                                color = if (on) pal.accent else pal.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Text(s.hint, color = pal.muted, fontSize = 12.sp)
                        }
                        if (on) RIcon(Ic.CHECK, pal.accent, 22.dp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово", color = pal.accent) } },
    )
}

// =====================================================================================
// Вторичные экраны
// =====================================================================================

@Composable
private fun PlaylistScreen(vm: MainViewModel) {
    val name = vm.openedPlaylist
    val pl = vm.playlists.find { it.name == name }
    val tracks = pl?.ids?.mapNotNull { vm.byId[it] } ?: emptyList()
    Column(Modifier.fillMaxSize()) {
        TopBar(name ?: "Плейлист", onBack = { vm.go(Screen.HOME) })
        if (tracks.isEmpty()) {
            CenterText("В плейлисте пока нет треков.\nНа вкладке «Треки» нажмите ⋮ у трека → «В плейлист».")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, t ->
                    TrackRow(
                        vm, t,
                        onClick = { vm.play(tracks, index) },
                        menu = listOf(
                            "Убрать из плейлиста" to { if (name != null) vm.removeFromPlaylist(name, t.id) },
                            "Поделиться" to { vm.share(t) },
                            "Удалить с телефона" to { vm.askDelete(t) },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopScreen(vm: MainViewModel) {
    val tracks = vm.topTracks()
    Column(Modifier.fillMaxSize()) {
        TopBar("Часто слушаю", onBack = { vm.go(Screen.HOME) }) {
            IconBtn(Ic.TRASH) { vm.clearStats() }
        }
        if (tracks.isEmpty()) {
            CenterText("Статистика пока пуста.\nТрек засчитывается после 30 секунд прослушивания.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, t ->
                    TrackRow(
                        vm, t,
                        onClick = { vm.play(tracks, index) },
                        menu = listOf(
                            "В плейлист" to { vm.askPlaylist(listOf(t.id)) },
                            "Поделиться" to { vm.share(t) },
                            "Удалить с телефона" to { vm.askDelete(t) },
                        ),
                        info = "Прослушано: ${vm.playCounts[t.id] ?: 0}",
                    )
                }
            }
        }
    }
}

@Composable
private fun EqualizerDialog(vm: MainViewModel, onClose: () -> Unit) {
    val pal = LocalPal.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = pal.menu,
        title = { Text("Эквалайзер", color = pal.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EQ_BANDS.forEachIndexed { i, hz ->
                    val db = vm.eqGains[i]
                    val freq = if (hz >= 1000f) "${"%.1f".format(hz / 1000f)} кГц" else "${hz.toInt()} Гц"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(freq, color = pal.text, fontSize = 14.sp)
                        Text("%+.0f дБ".format(db), color = pal.muted, fontSize = 14.sp)
                    }
                    Slider(
                        value = db,
                        onValueChange = { vm.setEqBand(i, Math.round(it).toFloat()) },
                        valueRange = -EQ_MAX_DB..EQ_MAX_DB,
                        colors = SliderDefaults.colors(
                            thumbColor = pal.accent,
                            activeTrackColor = pal.accent,
                            inactiveTrackColor = pal.muted.copy(alpha = 0.35f),
                        ),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово", color = pal.accent) } },
        dismissButton = { TextButton(onClick = { vm.resetEq() }) { Text("Сбросить", color = pal.muted) } },
    )
}

@Composable
private fun HistoryScreen(vm: MainViewModel) {
    val tracks = vm.history.mapNotNull { vm.byId[it] }
    Column(Modifier.fillMaxSize()) {
        TopBar("История", onBack = { vm.go(Screen.HOME) }) {
            IconBtn(Ic.TRASH) { vm.clearHistory() }
        }
        if (tracks.isEmpty()) {
            CenterText("История пуста")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, t ->
                    TrackRow(
                        vm, t,
                        onClick = { vm.play(tracks, index) },
                        menu = listOf(
                            "В плейлист" to { vm.askPlaylist(listOf(t.id)) },
                            "Поделиться" to { vm.share(t) },
                            "Удалить с телефона" to { vm.askDelete(t) },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenScreen(vm: MainViewModel) {
    val tracks = vm.hidden.mapNotNull { vm.byId[it] }
    Column(Modifier.fillMaxSize()) {
        TopBar("Скрытый список", onBack = { vm.go(Screen.HOME) })
        if (tracks.isEmpty()) {
            CenterText("Скрытых треков нет.\nЧтобы скрыть трек, нажмите ⋮ рядом с ним.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(tracks, key = { it.id }) { t ->
                    TrackRow(
                        vm, t,
                        onClick = { },
                        menu = listOf("Показать в списке" to { vm.unhide(t.id) }),
                    )
                }
            }
        }
    }
}

@Composable
private fun CutsScreen(vm: MainViewModel) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Список вырезов", onBack = { vm.go(Screen.HOME) })
        Text(
            "Музыка из включённых папок не показывается в списке треков.",
            color = pal.muted,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (vm.folders.isEmpty()) {
            CenterText("Папки с музыкой не найдены")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(vm.folders, key = { it }) { f ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.toggleFolder(f) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                f.trimEnd('/').substringAfterLast('/'),
                                color = pal.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(f, color = pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = f in vm.excluded,
                            onCheckedChange = { vm.toggleFolder(f) },
                            colors = SwitchDefaults.colors(checkedThumbColor = pal.onAccent, checkedTrackColor = pal.accent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    val pal = LocalPal.current
    Text(
        text.uppercase(),
        color = pal.muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        letterSpacing = 2.sp,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun SettingsScreen(vm: MainViewModel, onPickImage: () -> Unit) {
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Настройки", onBack = { vm.go(Screen.HOME) })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            SectionTitle("Фон")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPickImage,
                    colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent),
                ) { Text("Выбрать картинку") }
                if (vm.bgPath != null) {
                    OutlinedButton(onClick = { vm.clearBackground() }) { Text("Убрать", color = pal.text) }
                }
            }

            SectionTitle("Затемнение фона: ${(vm.dim * 100).toInt()}%")
            Slider(
                value = vm.dim,
                onValueChange = { vm.changeDim(it) },
                valueRange = 0f..0.9f,
                colors = SliderDefaults.colors(
                    thumbColor = pal.accent,
                    activeTrackColor = pal.accent,
                    inactiveTrackColor = pal.muted.copy(alpha = 0.35f),
                ),
            )
            if (vm.bgPath == null) {
                Text("Затемнение применяется, когда выбрана картинка.", color = pal.muted, fontSize = 13.sp)
            }

            SectionTitle("Цвет иконок")
            val iconColors: List<Color?> = ICON_COLORS.map { if (it == 0) null else Color(it) }
            ColorRow(iconColors, ICON_COLORS.indexOf(vm.iconColor).coerceAtLeast(0)) { vm.chooseIconColor(ICON_COLORS[it]) }

            SectionTitle("Цвет акцента")
            ColorRow(ACCENTS, vm.themeIndex.coerceIn(0, ACCENTS.lastIndex)) { vm.chooseTheme(it) }

            SectionTitle("Режим")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.toggleDark() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Тёмный режим", color = pal.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = vm.dark,
                    onCheckedChange = { vm.toggleDark() },
                    colors = SwitchDefaults.colors(checkedThumbColor = pal.onAccent, checkedTrackColor = pal.accent),
                )
            }

            SectionTitle("Виджет: прозрачность фона ${(vm.widgetTransparency * 100).toInt()}%")
            Slider(
                value = vm.widgetTransparency,
                onValueChange = { vm.changeWidgetTransparency(it) },
                colors = SliderDefaults.colors(
                    thumbColor = pal.accent,
                    activeTrackColor = pal.accent,
                    inactiveTrackColor = pal.muted.copy(alpha = 0.35f),
                ),
            )
            Text(
                "Добавьте виджет KnightWave на домашний экран: долгое нажатие на пустом месте → Виджеты.",
                color = pal.muted,
                fontSize = 13.sp,
            )

            SectionTitle("Музыка")
            OutlinedButton(onClick = { vm.reload() }) { Text("Обновить список треков", color = pal.text) }
            Text(
                "Стили звука (ретро, эхо, зал и другие) переключаются на экране плеера: нажмите на мини-плеер внизу.",
                color = pal.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

// =====================================================================================
// Диалоги
// =====================================================================================

@Composable
private fun PlaylistPicker(vm: MainViewModel) {
    val pal = LocalPal.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { vm.dismissPending() },
        containerColor = pal.menu,
        title = { Text("В плейлист", color = pal.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                vm.playlists.forEach { p ->
                    Text(
                        p.name,
                        color = pal.text,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.confirmPlaylist(p.name) }
                            .padding(vertical = 12.dp),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Новый плейлист") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) vm.confirmPlaylist(name) }) {
                Text("Создать", color = pal.accent)
            }
        },
        dismissButton = { TextButton(onClick = { vm.dismissPending() }) { Text("Отмена", color = pal.muted) } },
    )
}

/** Ползунок перемотки: тонкая скруглённая дорожка и круглый бегунок. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(value: Float, accent: Color, onChange: (Float) -> Unit, onFinished: () -> Unit) {
    Slider(
        value = value,
        onValueChange = onChange,
        onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth(),
        thumb = {
            Box(Modifier.size(22.dp).clip(CircleShape).background(accent))
        },
        track = { st ->
            val range = st.valueRange.endInclusive - st.valueRange.start
            val f = if (range > 0f) ((st.value - st.valueRange.start) / range).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.5f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(f)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        },
    )
}
