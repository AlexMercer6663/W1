package com.retrowave.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** Частоты полос эквалайзера, Гц. */
val EQ_BANDS = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

/** Предел усиления и ослабления одной полосы, дБ. */
const val EQ_MAX_DB = 12f

/** Пятиполосный эквалайзер: цепочка пиковых biquad-фильтров. */
class Equalizer(private val sampleRate: Int, private val channels: Int) {

    var gains: FloatArray? = null
        private set

    private val n = EQ_BANDS.size
    private val b0 = FloatArray(n)
    private val b1 = FloatArray(n)
    private val b2 = FloatArray(n)
    private val a1 = FloatArray(n)
    private val a2 = FloatArray(n)
    private val on = BooleanArray(n)
    private val z1 = Array(channels) { FloatArray(n) }
    private val z2 = Array(channels) { FloatArray(n) }
    private var preamp = 1f

    fun configure(db: FloatArray) {
        gains = db
        var top = 0f
        for (i in 0 until n) {
            val g = db.getOrElse(i) { 0f }.coerceIn(-EQ_MAX_DB, EQ_MAX_DB)
            val use = abs(g) > 0.05f && EQ_BANDS[i] < sampleRate * 0.45f
            if (use && !on[i]) for (c in 0 until channels) { z1[c][i] = 0f; z2[c][i] = 0f }
            on[i] = use
            if (!use) continue
            if (g > top) top = g
            val a = 10.0.pow(g / 40.0)
            val w = 2.0 * PI * EQ_BANDS[i] / sampleRate
            val alpha = sin(w) / 2.0 // добротность Q = 1
            val a0 = 1.0 + alpha / a
            b0[i] = ((1.0 + alpha * a) / a0).toFloat()
            b1[i] = (-2.0 * cos(w) / a0).toFloat()
            b2[i] = ((1.0 - alpha * a) / a0).toFloat()
            a1[i] = b1[i]
            a2[i] = ((1.0 - alpha / a) / a0).toFloat()
        }
        // Запас по громкости, чтобы поднятые полосы меньше хрипели.
        preamp = 10.0.pow(-top / 40.0).toFloat()
    }

    fun process(x: FloatArray) {
        for (c in 0 until channels) {
            var s = x[c] * preamp
            for (i in 0 until n) {
                if (!on[i]) continue
                val y = b0[i] * s + z1[c][i]
                z1[c][i] = b1[i] * s - a1[i] * y + z2[c][i]
                z2[c][i] = b2[i] * s - a2[i] * y
                s = y
            }
            // Мягкое ограничение пиков.
            val m = abs(s)
            if (m > 0.9f) {
                val lim = 0.9f + 0.1f * tanh((m - 0.9f) / 0.1f)
                s = if (s < 0f) -lim else lim
            }
            x[c] = s
        }
    }
}
