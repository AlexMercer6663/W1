package com.retrowave.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors

/**
 * Загружает обложку для уведомления и экрана блокировки из самого файла трека,
 * поэтому она совпадает с обложкой в приложении. Если в файле обложки нет,
 * показывается иконка приложения.
 */
@UnstableApi
class CoverBitmapLoader(context: Context) : BitmapLoader {

    private val ctx = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()

    // Готовые обложки текущего и соседних треков: при переключении система получает
    // картинку сразу и не успевает показать свою заглушку.
    private val ready = object : LinkedHashMap<Uri, ListenableFuture<Bitmap>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Uri, ListenableFuture<Bitmap>>?) = size > 8
    }

    private fun <T> async(block: () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        executor.execute {
            try {
                future.set(block())
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }

    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = async {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw IllegalStateException("не удалось декодировать картинку")
    }

    @Synchronized
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        ready[uri] ?: async { CoverCache.loadSync(ctx, uri.toString(), 512)?.let(::square) ?: appIcon() }
            .also { ready[uri] = it }

    /** Загрузить обложку заранее. */
    fun preload(uri: Uri) {
        loadBitmap(uri)
    }

    /** Квадрат из середины картинки, как в приложении: без полос по краям на экране блокировки. */
    private fun square(src: Bitmap): Bitmap {
        val side = minOf(src.width, src.height)
        if (src.width == src.height) return src
        return Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    }

    /** Значок приложения. Рисуем его сами: адаптивный значок BitmapFactory не читает. */
    private fun appIcon(): Bitmap {
        val icon = ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher) ?: error("нет обложки")
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 512, 512)
        icon.draw(Canvas(bmp))
        return bmp
    }
}
