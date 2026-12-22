package com.retrowave.player

import android.content.SharedPreferences
import android.app.Application
import android.app.RecoverableSecurityException
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen { HOME, PLAYER, HISTORY, HIDDEN, CUTS, SETTINGS, PLAYLIST, TOP, FOLDER }

@UnstableApi
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val player = AudioEngine.player(app)
    private val prefs = Prefs(app)

    /** Состояние прокрутки списка хранится здесь, чтобы не сбрасываться при переходе на другой экран. */
    val listState = LazyListState()

    // ---------- данные ----------
    var allTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var hasPermission by mutableStateOf(false)
        private set

    // ---------- навигация и режимы ----------
    var screen by mutableStateOf(Screen.HOME)
        private set
    var tab by mutableIntStateOf(0)
    var searchOpen by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var selectMode by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    var openedPlaylist by mutableStateOf<String?>(null)
        private set
    var pendingIds by mutableStateOf<List<String>?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    // ---------- сохраняемые настройки ----------
    var sortKey by mutableStateOf(prefs.sortKey)
        private set
    var sortAsc by mutableStateOf(prefs.sortAsc)
        private set
    var dark by mutableStateOf(prefs.dark)
        private set
    var themeIndex by mutableIntStateOf(prefs.themeIndex)
        private set
    var iconColor by mutableIntStateOf(prefs.iconColor)
        private set
    var dim by mutableFloatStateOf(prefs.dim)
        private set
    var bgPath by mutableStateOf(prefs.bgPath)
        private set
    var hidden by mutableStateOf(prefs.hidden)
        private set
    var excluded by mutableStateOf(prefs.excludedFolders)
        private set
    var history by mutableStateOf(prefs.history)
        private set
    var playlists by mutableStateOf(prefs.playlists)
        private set

    var playCounts by mutableStateOf(prefs.playCounts)
        private set
    var eqGains by mutableStateOf(prefs.eqGains)
        private set

    // ---------- удаление ----------
    /** Трек, удаление которого ждёт подтверждения (Android 10 и старше). */
    var confirmDelete by mutableStateOf<Track?>(null)
        private set
    /** Системное окно подтверждения, которое должен открыть экран. */
    var deleteSender by mutableStateOf<IntentSender?>(null)
        private set
    private var deleting: Track? = null

    // ---------- плеер ----------
    var current by mutableStateOf<Track?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var style by mutableStateOf(AudioEngine.style)
        private set
    var widgetTransparency by mutableFloatStateOf(prefs.widgetTransparency)
        private set
    var shuffle by mutableStateOf(prefs.shuffle)
        private set
    var repeatOne by mutableStateOf(prefs.repeatOne)
        private set

    // ---------- производные списки ----------
    val byId: Map<String, Track> by derivedStateOf { allTracks.associateBy { it.id } }

    val folders: List<String> by derivedStateOf {
        allTracks.map { it.folder }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    val visible: List<Track> by derivedStateOf {
        val q = if (searchOpen) query.trim().lowercase() else ""
        var l = allTracks.filter { it.id !in hidden && it.folder !in excluded }
        if (q.isNotEmpty()) {
            l = l.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        val cmp: Comparator<Track> = when (sortKey) {
            SortKey.TITLE -> Comparator<Track> { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
            SortKey.ARTIST -> Comparator<Track> { a, b -> a.artist.compareTo(b.artist, ignoreCase = true) }
            SortKey.DURATION -> Comparator<Track> { a, b -> a.durationSec.compareTo(b.durationSec) }
            SortKey.ADDED -> Comparator<Track> { a, b -> a.addedSec.compareTo(b.addedSec) }
        }
        l.sortedWith(if (sortAsc) cmp else cmp.reversed())
    }

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            // Во время перемотки плеер буферизует, но пауза не нажата: значок не должен мигать.
            isPlaying = p.wantsToPlay()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrent()
            current?.let { pushHistory(it.id) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            this@MainViewModel.shuffle = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            this@MainViewModel.repeatOne = repeatMode == Player.REPEAT_MODE_ONE
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            buffering = playbackState == Player.STATE_BUFFERING
            syncCurrent()
        }

        override fun onPlayerError(error: PlaybackException) {
            message = "Не удалось воспроизвести трек"
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
        }
    }

    // Избранное могли изменить кнопкой на экране блокировки.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "playlists") playlists = prefs.playlists
        if (key == "playCounts") playCounts = prefs.playCounts
    }

    init {
        player.addListener(listener)
        applyPlayMode()
        isPlaying = player.wantsToPlay()
        prefs.observe(prefsListener)
        syncCurrent()

        viewModelScope.launch {
            while (true) {
                if (player.mediaItemCount > 0) {
                    positionMs = player.currentPosition.coerceAtLeast(0L)
                    val d = player.duration
                    durationMs = if (d > 0) d else (current?.durationSec ?: 0) * 1000L
                }
                delay(300)
            }
        }
    }

    override fun onCleared() {
        player.removeListener(listener)
        prefs.stopObserving(prefsListener)
        super.onCleared()
    }

    private fun syncCurrent() {
        current = if (player.mediaItemCount > 0) AudioEngine.queue.getOrNull(player.currentMediaItemIndex) else null
    }

    // ---------- загрузка музыки ----------

    fun onPermission(granted: Boolean) {
        hasPermission = granted
        if (granted) reload() else message = "Без доступа к файлам список музыки пуст"
    }

    fun reload() {
        if (!hasPermission) return
        viewModelScope.launch {
            loading = true
            try {
                allTracks = withContext(Dispatchers.IO) { MusicRepository.load(getApplication()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось прочитать музыку"
            } finally {
                loading = false
            }
        }
    }

    // ---------- навигация ----------

    fun go(s: Screen) {
        screen = s
    }

    fun openPlaylist(name: String) {
        openedPlaylist = name
        screen = Screen.PLAYLIST
    }

    fun back() {
        when {
            selectMode -> exitSelect()
            searchOpen -> closeSearch()
            screen != Screen.HOME -> screen = Screen.HOME
        }
    }

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchOpen = false
        query = ""
    }

    // ---------- выбор нескольких треков ----------

    fun toggleSelectMode() {
        if (selectMode) exitSelect() else {
            selectMode = true
            selected = emptySet()
        }
    }

    fun exitSelect() {
        selectMode = false
        selected = emptySet()
    }

    fun toggleSelected(id: String) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun selectAllVisible() {
        val all = visible.map { it.id }.toSet()
        selected = if (selected.size == all.size) emptySet() else all
    }

    fun hideSelected() {
        if (selected.isEmpty()) return
        hideTracks(selected)
        exitSelect()
    }

    // ---------- сортировка и оформление ----------

    fun chooseSort(k: SortKey) {
        if (k == sortKey) sortAsc = !sortAsc else {
            sortKey = k
            sortAsc = true
        }
        prefs.sortKey = sortKey
        prefs.sortAsc = sortAsc
    }

    fun changeWidgetTransparency(v: Float) {
        widgetTransparency = v
        prefs.widgetTransparency = v
        WidgetUpdater.refresh(getApplication())
    }

    fun toggleDark() {
        dark = !dark
        prefs.dark = dark
    }

    fun chooseTheme(i: Int) {
        themeIndex = i
        prefs.themeIndex = i
    }

    fun chooseIconColor(argb: Int) {
        iconColor = argb
        prefs.iconColor = argb
    }

    fun changeDim(v: Float) {
        dim = v
        prefs.dim = v
    }

    fun pickBackground(uri: Uri) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    val ctx = getApplication<Application>()
                    ctx.filesDir.listFiles()?.filter { it.name.startsWith("bg_") }?.forEach { it.delete() }
                    val f = File(ctx.filesDir, "bg_${System.currentTimeMillis()}.img")
                    val input = ctx.contentResolver.openInputStream(uri) ?: error("нет доступа к файлу")
                    input.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    f.absolutePath
                }
                bgPath = path
                prefs.bgPath = path
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось загрузить картинку"
            }
        }
    }

    fun clearBackground() {
        bgPath?.let { File(it).delete() }
        bgPath = null
        prefs.bgPath = null
    }

    // ---------- скрытые треки и вырезанные папки ----------

    fun hideTracks(ids: Collection<String>) {
        hidden = hidden + ids
        prefs.hidden = hidden
        message = "Скрыто: ${ids.size}"
    }

    fun unhide(id: String) {
        hidden = hidden - id
        prefs.hidden = hidden
    }

    var openedFolder by mutableStateOf("")
        private set

    fun openFolder(folder: String) {
        openedFolder = folder
        screen = Screen.FOLDER
    }

    fun folderTracks(): List<Track> =
        allTracks.filter { it.folder == openedFolder }.sortedBy { it.title.lowercase() }

    fun toggleHidden(id: String) {
        hidden = if (id in hidden) hidden - id else hidden + id
        prefs.hidden = hidden
    }

    fun toggleFolder(folder: String) {
        excluded = if (folder in excluded) excluded - folder else excluded + folder
        prefs.excludedFolders = excluded
    }

    // ---------- плейлисты ----------

    fun askPlaylist(ids: List<String>) {
        val own = ids.filterNot { it.startsWith(EXTERNAL_PREFIX) }
        if (own.isNotEmpty()) pendingIds = own
    }

    fun dismissPending() {
        pendingIds = null
    }

    fun confirmPlaylist(name: String) {
        val ids = pendingIds ?: return
        addToPlaylist(name, ids)
        pendingIds = null
        exitSelect()
        message = "Добавлено в «${name.trim()}»"
    }

    fun addToPlaylist(name: String, ids: List<String>) {
        val n = name.trim()
        if (n.isEmpty()) return
        val old = playlists.find { it.name == n }
        val merged = Playlist(n, ((old?.ids ?: emptyList()) + ids).distinct())
        playlists = if (old == null) playlists + merged else playlists.map { if (it.name == n) merged else it }
        prefs.playlists = playlists
    }

    fun deletePlaylist(name: String) {
        playlists = playlists.filter { it.name != name }
        prefs.playlists = playlists
    }

    fun removeFromPlaylist(name: String, id: String) {
        playlists = playlists.map { if (it.name == name) Playlist(name, it.ids - id) else it }
        prefs.playlists = playlists
    }

    private fun pushHistory(id: String) {
        if (id.startsWith(EXTERNAL_PREFIX)) return
        history = (listOf(id) + history.filter { it != id }).take(100)
        prefs.history = history
    }

    fun clearHistory() {
        history = emptyList()
        prefs.history = emptyList()
    }

    // ---------- воспроизведение ----------

    fun play(list: List<Track>, index: Int) {
        if (index !in list.indices) return
        AudioEngine.queue = list
        player.setMediaItems(list.map { it.toMediaItem() }, index, 0L)
        player.prepare()
        player.play()
        try {
            val app = getApplication<Application>()
            app.startService(Intent(app, PlaybackService::class.java))
        } catch (_: Exception) {
            // Сервис нужен только для фонового режима и уведомления.
        }
        syncCurrent()
        current?.let { pushHistory(it.id) }
    }

    fun togglePlay() {
        val state = player.playbackState
        if (player.playWhenReady && (state == Player.STATE_READY || state == Player.STATE_BUFFERING)) {
            player.pause()
        } else {
            if (state == Player.STATE_IDLE) player.prepare()
            if (state == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun next() {
        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    fun previous() {
        if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) player.seekTo(0)
        else player.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms)
        positionMs = ms
    }

    private fun applyPlayMode() {
        player.shuffleModeEnabled = shuffle
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        prefs.shuffle = shuffle
        applyPlayMode()
        message = if (shuffle) "Случайный порядок" else "По порядку"
    }

    fun toggleRepeatOne() {
        repeatOne = !repeatOne
        prefs.repeatOne = repeatOne
        applyPlayMode()
        message = if (repeatOne) "Повтор одного трека" else "По порядку"
    }

    fun queueTracks(): List<Track> = AudioEngine.queue

    fun playQueueIndex(i: Int) {
        if (i in 0 until player.mediaItemCount) {
            player.seekTo(i, 0L)
            player.play()
        }
    }

    fun isFavorite(id: String): Boolean = playlists.find { it.name == FAVORITES }?.ids?.contains(id) == true

    fun toggleFavorite(id: String) {
        if (id.startsWith(EXTERNAL_PREFIX)) return
        if (isFavorite(id)) {
            removeFromPlaylist(FAVORITES, id)
            message = "Убрано из избранного"
        } else {
            addToPlaylist(FAVORITES, listOf(id))
            message = "Добавлено в избранное"
        }
    }

    fun selectStyle(s: SoundStyle) {
        AudioEngine.setStyle(s)
        style = s
    }

    // ---------- статистика и эквалайзер ----------

    fun topTracks(): List<Track> = playCounts.entries
        .sortedByDescending { it.value }
        .mapNotNull { byId[it.key] }
        .filter { it.id !in hidden && it.folder !in excluded }
        .take(50)

    fun clearStats() {
        playCounts = emptyMap()
        prefs.playCounts = emptyMap()
    }

    fun setEqBand(i: Int, db: Float) {
        applyEq(eqGains.copyOf().also { it[i] = db })
    }

    fun resetEq() = applyEq(FloatArray(EQ_BANDS.size))

    private fun applyEq(g: FloatArray) {
        eqGains = g
        AudioEngine.processor.eqGains = g
        prefs.eqGains = g
    }

    // ---------- поделиться и удалить ----------

    fun share(t: Track) {
        try {
            val app = getApplication<Application>()
            val uri = Uri.parse(t.url)
            val send = Intent(Intent.ACTION_SEND)
                .setType(app.contentResolver.getType(uri) ?: "audio/*")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri(t.title, uri)
            app.startActivity(
                Intent.createChooser(send, "Поделиться треком")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        } catch (e: Exception) {
            message = "Не удалось поделиться"
        }
    }

    fun askDelete(t: Track) {
        deleting = t
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val resolver = getApplication<Application>().contentResolver
                deleteSender = MediaStore.createDeleteRequest(resolver, listOf(Uri.parse(t.url))).intentSender
            } catch (e: Exception) {
                message = "Не удалось удалить трек"
            }
        } else {
            confirmDelete = t
        }
    }

    fun dismissDelete() {
        confirmDelete = null
    }

    /** Удаление на Android 10 и старше. */
    fun deleteNow() {
        confirmDelete = null
        val t = deleting ?: return
        viewModelScope.launch {
            try {
                val rows = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.delete(Uri.parse(t.url), null, null)
                }
                if (rows > 0) onDeleted(t) else message = "Не удалось удалить трек"
            } catch (e: SecurityException) {
                // Android 10 просит отдельное разрешение на чужой файл.
                if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
                    deleteSender = e.userAction.actionIntent.intentSender
                } else {
                    message = "Нет разрешения на удаление"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось удалить трек"
            }
        }
    }

    fun onDeleteSenderLaunched() {
        deleteSender = null
    }

    fun onDeleteResult(ok: Boolean) {
        val t = deleting ?: return
        if (!ok) return
        if (Build.VERSION.SDK_INT >= 30) onDeleted(t) else deleteNow()
    }

    private fun onDeleted(t: Track) {
        deleting = null
        // Убираем из очереди с конца. Список обновляется раньше плеера, чтобы индексы совпадали.
        for (i in AudioEngine.queue.indices.reversed()) {
            if (AudioEngine.queue.getOrNull(i)?.id == t.id && i < player.mediaItemCount) {
                AudioEngine.queue = AudioEngine.queue.filterIndexed { k, _ -> k != i }
                player.removeMediaItem(i)
            }
        }
        syncCurrent()
        allTracks = allTracks.filter { it.id != t.id }
        playlists = playlists.map { Playlist(it.name, it.ids - t.id) }
        prefs.playlists = playlists
        history = history - t.id
        prefs.history = history
        hidden = hidden - t.id
        prefs.hidden = hidden
        playCounts = playCounts - t.id
        prefs.playCounts = playCounts
        message = "Трек удалён"
    }

    // ---------- файл из другого приложения ----------

    fun openExternal(uri: Uri) {
        viewModelScope.launch {
            try {
                val t = withContext(Dispatchers.IO) { readExternal(uri) }
                play(listOf(t), 0)
                screen = Screen.PLAYER
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось открыть файл"
            }
        }
    }

    private fun readExternal(uri: Uri): Track {
        val app = getApplication<Application>()
        // Проверяем, что файл вообще читается.
        app.contentResolver.openInputStream(uri)?.close() ?: error("нет доступа к файлу")

        var name: String? = null
        try {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) name = it.getString(0)
            }
        } catch (_: Exception) {
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs = 0L
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(app, uri)
            title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            // Без тегов покажем имя файла.
        } finally {
            r.release()
        }

        return Track(
            id = EXTERNAL_PREFIX + uri,
            title = title?.takeIf { it.isNotBlank() }
                ?: (name ?: uri.lastPathSegment ?: "Аудиофайл").substringBeforeLast('.'),
            artist = artist?.takeIf { it.isNotBlank() } ?: "Неизвестный исполнитель",
            album = album.orEmpty(),
            coverUrl = null,
            url = uri.toString(),
            durationSec = (durationMs / 1000).toInt(),
            addedSec = 0L,
            folder = "",
        )
    }

    private fun Track.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    // Адрес самого трека: CoverBitmapLoader достанет обложку из его файла.
                    .setArtworkUri(Uri.parse(url))
                    .build(),
            )
            .build()
}
