package com.retrowave.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Встраивается в аудиотракт ExoPlayer и пропускает PCM 16 бит через [FxEngine].
 * Стиль меняется «на лету» через [params] без перезапуска трека.
 */
@UnstableApi
class StyleAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var params: FxParams = FxParams.NONE

    /** Усиление полос эквалайзера, дБ. Массив не менять, а заменять новым. */
    @Volatile
    var eqGains: FloatArray = FloatArray(EQ_BANDS.size)

    private var engine: FxEngine? = null
    private var equalizer: Equalizer? = null
    private var frame = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..8 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            // Процессор для такого формата просто выключается.
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        val f = inputAudioFormat
        if (f.encoding == C.ENCODING_PCM_16BIT && f.channelCount in 1..8 && f.sampleRate > 0) {
            engine = FxEngine(f.sampleRate, f.channelCount)
            equalizer = Equalizer(f.sampleRate, f.channelCount)
            frame = FloatArray(f.channelCount)
        } else {
            engine = null
            equalizer = null
        }
    }

    override fun onReset() {
        engine = null
        equalizer = null
        frame = FloatArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return

        val out = replaceOutputBuffer(size)
        val eng = engine
        val p = params

        val eq = equalizer
        val gains = eqGains
        val useEq = gains.any { it != 0f }

        if (eng == null || eq == null || (p.isBypass && !useEq)) {
            out.put(inputBuffer)
        } else {
            if (p !== eng.params) eng.configure(p)
            if (useEq && gains !== eq.gains) eq.configure(gains)
            val ch = eng.channels
            val frames = size / (2 * ch)
            for (n in 0 until frames) {
                for (c in 0 until ch) frame[c] = inputBuffer.getShort() * (1f / 32768f)
                if (!p.isBypass) eng.process(frame)
                if (useEq) eq.process(frame)
                for (c in 0 until ch) {
                    val v = (frame[c] * 32767f).roundToInt().coerceIn(-32768, 32767)
                    out.putShort(v.toShort())
                }
            }
            out.put(inputBuffer) // остаток, если буфер оборвался посреди кадра
        }
        out.flip()
    }
}
