package com.retrowave.player

import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor

/**
 * Единый плеер на весь процесс: его используют и экран, и фоновый сервис.
 * Все обращения к плееру — из главного потока.
 */
@UnstableApi
object AudioEngine {

    val processor = StyleAudioProcessor()

    /** Текущая очередь воспроизведения (индексы совпадают с очередью ExoPlayer). */
    @Volatile
    var queue: List<Track> = emptyList()

    var style: SoundStyle = SoundStyle.ORIGINAL
        private set

    @Volatile
    private var instance: ExoPlayer? = null

    /** Плеер, если он уже создан (не создаёт новый). */
    fun existing(): ExoPlayer? = instance

    fun player(context: Context): ExoPlayer =
        instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

    private fun build(appContext: Context): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false) // нам нужен PCM 16 бит
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf<AudioProcessor>(processor))
                    .build()
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Многие MP3/AAC (особенно скачанные из интернета) не содержат таблицы перемотки.
        // Без этих флагов ExoPlayer считает такой файл неперематываемым: перемотка не работает
        // или начинает трек заново. Здесь включаем перемотку по среднему битрейту и по индексу.
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)

        val player = ExoPlayer.Builder(appContext, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(appContext, extractors))
            .setAudioAttributes(attrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.setSeekParameters(SeekParameters.EXACT)
        processor.eqGains = Prefs(appContext).eqGains
        // Считает прослушивания, в том числе когда экран приложения закрыт.
        player.addListener(PlayCounter(appContext, player))
        // Виджет на домашнем экране обновляется при смене трека, паузе и смене режима.
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED,
                    )
                ) WidgetUpdater.refresh(appContext)

                // Плеер на экране блокировки могли закрыть, и сервис остановился. Поднимаем его
                // при любом запуске музыки: из приложения, с виджета или с гарнитуры.
                if (events.containsAny(
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                    ) && p.wantsToPlay()
                ) {
                    try {
                        appContext.startService(Intent(appContext, PlaybackService::class.java))
                    } catch (_: Exception) {
                        // Из фона запуск может быть запрещён, музыка при этом продолжает играть.
                    }
                }
            }
        })
        return player
    }

    fun setStyle(newStyle: SoundStyle) {
        style = newStyle
        processor.params = newStyle.fx
        instance?.playbackParameters = PlaybackParameters(newStyle.speed, newStyle.pitch)
    }
}

/** Пользователь хочет, чтобы музыка играла (буферизация при перемотке паузой не считается). */
fun Player.wantsToPlay(): Boolean =
    playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)
