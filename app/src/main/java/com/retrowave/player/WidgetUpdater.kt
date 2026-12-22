package com.retrowave.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.retrowave.player.ui.ACCENTS
import java.util.concurrent.Executors

/** Обновляет виджеты на домашнем экране. Вызывать нужно с главного потока. */
@UnstableApi
object WidgetUpdater {

    const val ACTION_PLAY = "com.retrowave.player.widget.PLAY"
    const val ACTION_NEXT = "com.retrowave.player.widget.NEXT"
    const val ACTION_PREV = "com.retrowave.player.widget.PREV"
    const val ACTION_SHUFFLE = "com.retrowave.player.widget.SHUFFLE"
    const val ACTION_REPEAT = "com.retrowave.player.widget.REPEAT"

    private val ICON = Color.parseColor("#E6E6E6")

    private val executor = Executors.newSingleThreadExecutor()

    private fun iconBitmap(context: Context, res: Int): Bitmap {
        val d = ContextCompat.getDrawable(context, res)!!
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 96, 96)
        d.draw(Canvas(bmp))
        return bmp
    }

    fun refresh(context: Context, extraId: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = (mgr.getAppWidgetIds(ComponentName(app, KnightWidgetProvider::class.java)).toList() + extraId)
            .filter { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            .distinct()
            .toIntArray()
        if (ids.isEmpty()) return

        val prefs = Prefs(app)
        val player = AudioEngine.existing()
        val item = if (player != null && player.mediaItemCount > 0) player.currentMediaItem else null
        if (item != null) {
            prefs.lastTitle = item.mediaMetadata.title?.toString() ?: ""
            prefs.lastArtist = item.mediaMetadata.artist?.toString() ?: ""
            prefs.lastUri = item.localConfiguration?.uri?.toString() ?: ""
        }
        val title = prefs.lastTitle
        val artist = prefs.lastArtist
        val uri = prefs.lastUri
        val playing = player?.wantsToPlay() == true
        val hasQueue = (player?.mediaItemCount ?: 0) > 0
        val shuffle = player?.shuffleModeEnabled ?: prefs.shuffle
        val repeatOne = if (player != null) player.repeatMode == Player.REPEAT_MODE_ONE else prefs.repeatOne
        val alpha = ((1f - prefs.widgetTransparency.coerceIn(0f, 1f)) * 255f).toInt().coerceIn(0, 255)
        val accent = ACCENTS[prefs.themeIndex.coerceIn(0, ACCENTS.lastIndex)].toArgb()

        executor.execute {
            try {
                val views = RemoteViews(app.packageName, R.layout.widget_player)
                views.setTextViewText(R.id.w_title, if (title.isEmpty()) "KnightWave" else title)
                views.setTextViewText(R.id.w_artist, if (title.isEmpty()) "Выберите трек в приложении" else artist)

                val bmp = if (uri.isNotEmpty()) CoverCache.loadSync(app, uri, 256) else null
                if (bmp != null) views.setImageViewBitmap(R.id.w_cover, bmp)
                else views.setImageViewResource(R.id.w_cover, R.mipmap.ic_launcher)

                // Значки отдаём картинками, а не номерами ресурсов: после обновления приложения
                // лаунчер может помнить старые номера и показывать чужой значок.
                fun icon(view: Int, res: Int) = views.setImageViewBitmap(view, iconBitmap(app, res))
                icon(R.id.w_play, if (playing) R.drawable.w_pause else R.drawable.w_play)
                icon(R.id.w_repeat, if (repeatOne) R.drawable.w_repeat_one else R.drawable.w_order)
                icon(R.id.w_shuffle, R.drawable.w_shuffle)
                icon(R.id.w_prev, R.drawable.w_prev)
                icon(R.id.w_next, R.drawable.w_next)
                views.setInt(R.id.w_shuffle, "setColorFilter", if (shuffle) accent else ICON)
                views.setInt(R.id.w_repeat, "setColorFilter", if (repeatOne) accent else ICON)
                views.setInt(R.id.w_bg, "setImageAlpha", alpha)

                val open = PendingIntent.getActivity(
                    app, 10,
                    Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                fun broadcast(action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
                    app, code,
                    Intent(app, KnightWidgetProvider::class.java)
                        .setAction(action)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.w_cover, open)
                views.setOnClickPendingIntent(R.id.w_title, open)
                views.setOnClickPendingIntent(R.id.w_artist, open)
                // Если очереди нет (процесс был остановлен), «играть» открывает приложение.
                views.setOnClickPendingIntent(R.id.w_play, if (hasQueue) broadcast(ACTION_PLAY, 1) else open)
                views.setOnClickPendingIntent(R.id.w_prev, broadcast(ACTION_PREV, 2))
                views.setOnClickPendingIntent(R.id.w_next, broadcast(ACTION_NEXT, 3))
                views.setOnClickPendingIntent(R.id.w_shuffle, broadcast(ACTION_SHUFFLE, 4))
                views.setOnClickPendingIntent(R.id.w_repeat, broadcast(ACTION_REPEAT, 5))

                for (id in ids) {
                    // Размер каждого виджета свой: на маленьком прячем лишнее.
                    val o = mgr.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
                    val sized = if (Build.VERSION.SDK_INT >= 28) RemoteViews(views) else views
                    fun show(view: Int, visible: Boolean) =
                        sized.setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
                    // Обложка уменьшается вместе с виджетом и прячется только на совсем маленьком.
                    show(R.id.w_cover, w >= 180 && h >= 56)
                    show(R.id.w_shuffle, w >= 250)
                    show(R.id.w_repeat, w >= 250)
                    show(R.id.w_prev, w >= 110)
                    show(R.id.w_next, w >= 110)
                    show(R.id.w_title, h >= 80 && w >= 110)
                    show(R.id.w_artist, h >= 100 && w >= 110)
                    mgr.updateAppWidget(id, sized)
                }
            } catch (e: Exception) {
                // Виджет не должен ронять приложение.
            }
        }
    }
}
