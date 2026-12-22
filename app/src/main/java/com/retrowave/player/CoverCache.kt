package com.retrowave.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Обложка берётся из самого файла трека (встроенная картинка), поэтому у каждого трека своя.
 * Результаты кэшируются в памяти, одновременно грузится не больше трёх обложек.
 */
object CoverCache {

    private val cache = LruCache<String, Bitmap>(120)
    private val missing: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    private val gate = Semaphore(3)

    private fun key(uri: String, px: Int) = "$uri@$px"

    fun peek(uri: String, px: Int): Bitmap? = cache.get(key(uri, px))

    suspend fun load(ctx: Context, uri: String, px: Int): Bitmap? {
        val k = key(uri, px)
        cache.get(k)?.let { return it }
        if (k in missing) return null
        return gate.withPermit {
            withContext(Dispatchers.IO) {
                val bmp = try {
                    decode(ctx, Uri.parse(uri), px)
                } catch (e: Exception) {
                    null
                }
                if (bmp != null) cache.put(k, bmp) else missing.add(k)
                bmp
            }
        }
    }

    /** Блокирующая версия для фоновых потоков (уведомление, экран блокировки). */
    fun loadSync(ctx: Context, uri: String, px: Int): Bitmap? {
        val k = key(uri, px)
        cache.get(k)?.let { return it }
        if (k in missing) return null
        val bmp = try {
            decode(ctx, Uri.parse(uri), px)
        } catch (e: Exception) {
            null
        }
        if (bmp != null) cache.put(k, bmp) else missing.add(k)
        return bmp
    }

    private fun decode(ctx: Context, uri: Uri, px: Int): Bitmap? {
        // Берём только картинку, вшитую в сам файл. Системное превью (loadThumbnail) при её
        // отсутствии подставляет обложку другого трека из той же папки или альбома.
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(ctx, uri)
            val bytes = mmr.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= px) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } finally {
            mmr.release()
        }
    }
}
