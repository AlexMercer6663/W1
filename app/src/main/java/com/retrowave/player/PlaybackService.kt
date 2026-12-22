package com.retrowave.player

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Фоновое воспроизведение: уведомление с кнопками, управление с экрана блокировки и гарнитуры.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private companion object {
        const val MODE_ORDER = 0
        const val MODE_SHUFFLE = 1
        const val MODE_ONE = 2
    }

    private var session: MediaSession? = null
    private val covers by lazy { CoverBitmapLoader(this) }

    override fun onCreate() {
        super.onCreate()
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setMediaNotificationProvider(object : DefaultMediaNotificationProvider(this) {
            // Шлем ставим левее кнопок управления (для Android 12 и старше).
            override fun getMediaButtons(
                session: MediaSession,
                playerCommands: Player.Commands,
                customLayout: ImmutableList<CommandButton>,
                showPauseButton: Boolean,
            ): ImmutableList<CommandButton> =
                ImmutableList.builder<CommandButton>()
                    .addAll(customLayout.take(1))
                    .addAll(super.getMediaButtons(session, playerCommands, ImmutableList.of(), showPauseButton))
                    .addAll(customLayout.drop(1))
                    .build()
        })
        val s = MediaSession.Builder(this, sessionPlayer(AudioEngine.player(this)))
            .setSessionActivity(openApp)
            .setCallback(callback)
            .setBitmapLoader(covers)
            .build()
        session = s
        addSession(s)
        AudioEngine.player(this).addListener(trackListener)
        prefs.observe(prefsListener)
        preloadCovers()
        updateKnight()
    }

    /**
     * Пока трек загружается, плеер ещё не знает его длину, и на экране блокировки
     * пропадает полоса воспроизведения. До этого момента отдаём длину из библиотеки.
     */
    private fun sessionPlayer(player: Player): Player = object : ForwardingPlayer(player) {
        override fun getDuration(): Long = orKnown(super.getDuration())

        override fun getContentDuration(): Long = orKnown(super.getContentDuration())

        private fun orKnown(real: Long): Long {
            if (real != C.TIME_UNSET) return real
            val t = AudioEngine.queue.getOrNull(currentMediaItemIndex)
            return if (t != null && t.id == currentMediaItem?.mediaId && t.durationSec > 0) {
                t.durationSec * 1000L
            } else {
                C.TIME_UNSET
            }
        }
    }

    /** Какие значки сейчас на кнопках, чтобы не перерисовывать уведомление зря. */
    private var shownButtons: Pair<Boolean, Int>? = null

    private val favorite = SessionCommand("com.retrowave.player.FAVORITE", Bundle.EMPTY)
    private val repeat = SessionCommand("com.retrowave.player.REPEAT", Bundle.EMPTY)
    private val prefs by lazy { Prefs(this) }

    private val trackListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            preloadCovers()
            updateKnight()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            preloadCovers()
            updateKnight()
        }
        override fun onRepeatModeChanged(repeatMode: Int) = updateKnight()
    }
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "playlists") updateKnight()
    }

    private fun preloadCovers() {
        val p = AudioEngine.existing() ?: return
        if (p.mediaItemCount == 0) return
        for (i in intArrayOf(p.currentMediaItemIndex, p.nextMediaItemIndex, p.previousMediaItemIndex)) {
            if (i != C.INDEX_UNSET) p.getMediaItemAt(i).mediaMetadata.artworkUri?.let(covers::preload)
        }
    }

    private fun isFavorite(id: String) =
        prefs.playlists.any { it.name == FAVORITES && id in it.ids }

    private val handler = Handler(Looper.getMainLooper())
    private val refreshKnight = Runnable { drawKnight() }

    /** Несколько изменений подряд сливаем в одно обновление кнопок. */
    private fun updateKnight() {
        handler.removeCallbacks(refreshKnight)
        handler.postDelayed(refreshKnight, 80L)
    }

    private fun drawKnight() {
        val id = AudioEngine.existing()?.currentMediaItem?.mediaId
        val on = id != null && isFavorite(id)
        val p = AudioEngine.existing()
        val mode = when {
            p?.repeatMode == Player.REPEAT_MODE_ONE -> MODE_ONE
            p?.shuffleModeEnabled == true -> MODE_SHUFFLE
            else -> MODE_ORDER
        }
        if (shownButtons == on to mode) return
        shownButtons = on to mode
        val button = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setIconResId(if (on) R.drawable.w_knight_on else R.drawable.w_knight)
            .setDisplayName(if (on) "Убрать из избранного" else "В избранное")
            .setSessionCommand(favorite)
            .build()
        // Пятая кнопка справа: с ней пауза оказывается ровно по центру.
        val modeButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setIconResId(
                when (mode) {
                    MODE_ONE -> R.drawable.w_repeat_one
                    MODE_SHUFFLE -> R.drawable.w_shuffle
                    else -> R.drawable.w_order
                },
            )
            .setDisplayName(
                when (mode) {
                    MODE_ONE -> "Повтор одного трека"
                    MODE_SHUFFLE -> "Случайный порядок"
                    else -> "По порядку"
                },
            )
            .setSessionCommand(repeat)
            .build()
        session?.setCustomLayout(ImmutableList.of(button, modeButton))
    }

    private fun toggleFavorite() {
        val id = AudioEngine.existing()?.currentMediaItem?.mediaId ?: return
        if (id.startsWith(EXTERNAL_PREFIX)) return
        val all = prefs.playlists
        val fav = all.find { it.name == FAVORITES } ?: Playlist(FAVORITES, emptyList())
        val changed = Playlist(FAVORITES, if (id in fav.ids) fav.ids - id else fav.ids + id)
        prefs.playlists = if (all.any { it.name == FAVORITES }) {
            all.map { if (it.name == FAVORITES) changed else it }
        } else {
            all + changed
        }
        updateKnight()
    }

    /** По кругу: по порядку, случайный порядок, повтор одного трека. */
    private fun toggleRepeat() {
        val p = AudioEngine.existing() ?: return
        val one = p.repeatMode == Player.REPEAT_MODE_ONE
        val shuffle = !one && !p.shuffleModeEnabled
        val repeatOne = !one && p.shuffleModeEnabled
        // Порядок важен: иначе на долю секунды мелькнёт лишний значок.
        // Повтор включаем до выключения случайного порядка, а выключаем после.
        if (repeatOne) {
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.shuffleModeEnabled = false
        } else {
            p.shuffleModeEnabled = shuffle
            p.repeatMode = Player.REPEAT_MODE_OFF
        }
        prefs.shuffle = shuffle
        prefs.repeatOne = repeatOne
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(favorite).add(repeat).build(),
                )
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == favorite.customAction) toggleFavorite()
            if (customCommand.customAction == repeat.customAction) toggleRepeat()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        AudioEngine.existing()?.removeListener(trackListener)
        handler.removeCallbacks(refreshKnight)
        prefs.stopObserving(prefsListener)
        session?.release()
        session = null
        super.onDestroy()
    }
}
