package com.retrowave.player

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

@UnstableApi
class KnightWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        WidgetUpdater.refresh(context, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val p = AudioEngine.existing() ?: return
        val prefs = Prefs(context)
        when (intent.action) {
            WidgetUpdater.ACTION_PLAY -> {
                if (p.wantsToPlay()) {
                    p.pause()
                } else {
                    if (p.playbackState == Player.STATE_IDLE) p.prepare()
                    if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
                    p.play()
                }
            }
            WidgetUpdater.ACTION_NEXT -> if (p.hasNextMediaItem()) p.seekToNextMediaItem()
            WidgetUpdater.ACTION_PREV -> {
                if (p.currentPosition > 3000 || !p.hasPreviousMediaItem()) p.seekTo(0)
                else p.seekToPreviousMediaItem()
            }
            WidgetUpdater.ACTION_SHUFFLE -> {
                val v = !p.shuffleModeEnabled
                p.shuffleModeEnabled = v
                prefs.shuffle = v
            }
            WidgetUpdater.ACTION_REPEAT -> {
                val v = p.repeatMode != Player.REPEAT_MODE_ONE
                p.repeatMode = if (v) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                prefs.repeatOne = v
            }
            else -> return
        }
        // Без сервиса на экране блокировки нет плеера. Нажатие на виджет разрешает его запустить.
        if (p.mediaItemCount > 0 && p.playWhenReady) {
            try {
                context.startService(Intent(context, PlaybackService::class.java))
            } catch (_: Exception) {
                // Система не разрешила запуск: музыка играет без карточки плеера.
            }
        }
        WidgetUpdater.refresh(context)
    }
}
