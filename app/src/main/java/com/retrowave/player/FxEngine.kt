package com.retrowave.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Чистый DSP без зависимостей от Android: обрабатывает один кадр (по одному сэмплу на канал) за вызов.
 * Для каждой комбинации (частота дискретизации, число каналов) создаётся свой экземпляр.
 */
class FxEngine(private val sampleRate: Int, val channels: Int) {

    private val twoPi = (2.0 * PI).toFloat()

    // --- wobble (модулируемая линия задержки) ---
    private val wobSize = 4096
    private val wobMask = wobSize - 1
    private val wob = Array(channels) { FloatArray(wobSize) }
    private var wobWrite = 0
    private var wobPhase = 0f

    // --- sample-rate hold / фильтры ---
    private val held = FloatArray(channels)
    private var holdAcc = 0f
    private val hpState = FloatArray(channels)
    private val lp1 = FloatArray(channels)
    private val lp2 = FloatArray(channels)
    private val bassState = FloatArray(channels)

    // --- эхо ---
    private val echoSize = sampleRate + 1
    private val echo = Array(channels) { FloatArray(echoSize) }
    private var echoWrite = 0

    // --- реверберация (Schroeder/Freeverb-подобная) ---
    private val combs = Array(channels) { c ->
        Array(COMB_TUNING.size) { i -> Comb(scaled(COMB_TUNING[i] + if (c % 2 == 1) STEREO_SPREAD else 0)) }
    }
    private val allpasses = Array(channels) { c ->
        Array(AP_TUNING.size) { i -> Allpass(scaled(AP_TUNING[i] + if (c % 2 == 1) STEREO_SPREAD else 0)) }
    }

    private var panPhase = 0f
    private var seed = 22222

    var params: FxParams = FxParams.NONE
        private set

    // производные коэффициенты
    private var aHp = 0f
    private var aLp = 0f
    private var aBass = 0f
    private var qLevels = 0f
    private var driveNorm = 1f
    private var wobDepth = 0f
    private var wobBase = 2f
    private var wobInc = 0f
    private var echoSamples = 0
    private var rvFeedback = 0.7f
    private var rvDamp = 0.3f
    private var panInc = 0f

    init {
        configure(FxParams.NONE)
    }

    private fun scaled(n: Int): Int = max(1, (n * sampleRate / 44100f).toInt())

    private fun coef(hz: Float): Float =
        if (hz <= 0f) 0f else (1.0 - exp(-2.0 * PI * hz / sampleRate)).toFloat()

    /** Применяет новые параметры, не сбрасывая «хвосты» эхо и реверберации. */
    fun configure(p: FxParams) {
        params = p
        aHp = coef(p.hpHz)
        aLp = coef(p.lpHz)
        aBass = coef(BASS_HZ)
        qLevels = if (p.bits in 1..15) (1 shl (p.bits - 1)).toFloat() else 0f
        driveNorm = if (p.drive > 0f) tanh(1f + p.drive) else 1f
        wobDepth = (p.wobbleMs * 0.001f * sampleRate).coerceIn(0f, 1500f)
        wobBase = wobDepth + 2f
        wobInc = (2.0 * PI * p.wobbleHz / sampleRate).toFloat()
        echoSamples = min((p.echoMs * 0.001f * sampleRate).toInt(), echoSize - 1)
        val room = p.reverbRoom.coerceIn(0f, 1f)
        rvFeedback = 0.70f + 0.28f * room
        rvDamp = 0.45f - 0.25f * room
        panInc = (2.0 * PI * PAN_HZ / sampleRate).toFloat()
    }

    private fun rand(): Float {
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 17)
        seed = seed xor (seed shl 5)
        return seed / 2147483648f // [-1, 1)
    }

    private fun softClip(x: Float): Float {
        val a = abs(x)
        if (a < 0.7f) return x
        val y = 0.7f + 0.3f * tanh((a - 0.7f) / 0.3f)
        return if (x < 0f) -y else y
    }

    /** Обрабатывает кадр на месте: x.size >= channels, значения в диапазоне примерно [-1, 1]. */
    fun process(x: FloatArray) {
        val p = params

        // общий для кадра LFO wobble
        var lfo = 0f
        if (wobDepth > 0f) {
            lfo = sin(wobPhase)
            wobPhase += wobInc
            if (wobPhase > twoPi) wobPhase -= twoPi
        }

        // sample-rate hold: нужно ли взять новый сэмпл на этом кадре
        var tick = true
        if (p.rateDiv > 1f) {
            holdAcc += 1f
            if (holdAcc >= p.rateDiv) holdAcc -= p.rateDiv else tick = false
        }

        // щелчок винила (общий для каналов)
        var pop = 0f
        if (p.crackle > 0f && abs(rand()) < p.crackle) pop = rand() * 0.3f

        for (c in 0 until channels) {
            var s = x[c]

            if (wobDepth > 0f) {
                val buf = wob[c]
                buf[wobWrite] = s
                var rp = wobWrite - (wobBase + wobDepth * lfo)
                if (rp < 0f) rp += wobSize
                val i0 = rp.toInt()
                val fr = rp - i0
                val a0 = buf[i0 and wobMask]
                val a1 = buf[(i0 + 1) and wobMask]
                s = a0 + (a1 - a0) * fr
            }

            if (p.rateDiv > 1f) {
                if (tick) held[c] = s
                s = held[c]
            }

            if (qLevels > 0f) s = round(s * qLevels) / qLevels

            if (aHp > 0f) {
                hpState[c] += aHp * (s - hpState[c])
                s -= hpState[c]
            }
            if (aLp > 0f) {
                lp1[c] += aLp * (s - lp1[c])
                s = lp1[c]
                if (p.lpStages > 1) {
                    lp2[c] += aLp * (s - lp2[c])
                    s = lp2[c]
                }
            }

            if (p.bassGain > 0f) {
                bassState[c] += aBass * (s - bassState[c])
                s += bassState[c] * p.bassGain
            }

            if (p.drive > 0f) s = tanh(s * (1f + p.drive)) / driveNorm

            if (p.hiss > 0f) s += rand() * p.hiss
            s += pop

            if (p.echoMix > 0f && echoSamples > 0) {
                val buf = echo[c]
                var r = echoWrite - echoSamples
                if (r < 0) r += echoSize
                val y = buf[r]
                buf[echoWrite] = s + y * p.echoFeedback
                s += y * p.echoMix
            }

            if (p.reverbMix > 0f) {
                val inp = s * 0.15f
                var sum = 0f
                val cb = combs[c]
                for (k in cb.indices) sum += cb[k].process(inp, rvFeedback, rvDamp)
                val ap = allpasses[c]
                for (k in ap.indices) sum = ap[k].process(sum)
                s = s * (1f - p.reverbMix * 0.25f) + sum * p.reverbMix * 1.4f
            }

            x[c] = s * p.outGain
        }

        wobWrite = (wobWrite + 1) and wobMask
        if (echoSamples > 0) {
            echoWrite++
            if (echoWrite >= echoSize) echoWrite = 0
        }

        if (p.autoPan && channels >= 2) {
            val pos = 0.5f + 0.42f * sin(panPhase)
            val ang = pos * (PI / 2.0).toFloat()
            x[0] *= cos(ang) * SQRT2
            x[1] *= sin(ang) * SQRT2
            panPhase += panInc
            if (panPhase > twoPi) panPhase -= twoPi
        }

        for (c in 0 until channels) x[c] = softClip(x[c])
    }

    private class Comb(size: Int) {
        private val buf = FloatArray(max(size, 1))
        private var idx = 0
        private var store = 0f
        fun process(x: Float, feedback: Float, damp: Float): Float {
            val out = buf[idx]
            store = out * (1f - damp) + store * damp
            buf[idx] = x + store * feedback
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    private class Allpass(size: Int) {
        private val buf = FloatArray(max(size, 1))
        private var idx = 0
        fun process(x: Float): Float {
            val b = buf[idx]
            val out = -x + b
            buf[idx] = x + b * 0.5f
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    private companion object {
        val COMB_TUNING = intArrayOf(1116, 1188, 1277, 1356)
        val AP_TUNING = intArrayOf(556, 441)
        const val STEREO_SPREAD = 23
        const val BASS_HZ = 140f
        const val PAN_HZ = 0.15f
        const val SQRT2 = 1.4142135f
    }
}
