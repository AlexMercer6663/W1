package com.retrowave.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/** Засчитывает прослушивание после 30 секунд игры (для короткого трека после половины). */
class PlayCounter(context: Context, private val player: Player) : Player.Listener {

    private val prefs = Prefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private var playedMs = 0L
    private var counted = false

    private val tick = object : Runnable {
        override fun run() {
            val id = player.currentMediaItem?.mediaId
            if (!counted && id != null && !id.startsWith(EXTERNAL_PREFIX)) {
                playedMs += 1000L
                val d = player.duration
                val need = if (d > 0) minOf(30_000L, d / 2) else 30_000L
                if (playedMs >= need) {
                    counted = true
                    prefs.addPlay(id)
                }
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        handler.removeCallbacks(tick)
        if (isPlaying) handler.postDelayed(tick, 1000L)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        playedMs = 0L
        counted = false
    }
}
