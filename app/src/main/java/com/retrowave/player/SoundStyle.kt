package com.retrowave.player

/**
 * Параметры цепочки эффектов. Порядок обработки в [FxEngine]:
 * wobble -> sample-rate hold -> bitcrush -> HP/LP -> bass -> drive -> hiss/crackle -> echo -> reverb -> auto-pan.
 * Нулевое значение параметра = соответствующий блок выключен.
 */
data class FxParams(
    val wobbleHz: Float = 0f,       // скорость "плавающей" плёнки
    val wobbleMs: Float = 0f,       // глубина плавания, мс
    val rateDiv: Float = 1f,        // во сколько раз занизить частоту дискретизации
    val bits: Int = 0,              // разрядность (0 = выкл)
    val hpHz: Float = 0f,           // фильтр высоких частот
    val lpHz: Float = 0f,           // фильтр низких частот
    val lpStages: Int = 1,          // крутизна LP (1 или 2 каскада)
    val bassGain: Float = 0f,       // добавка баса (линейный множитель низкой полосы)
    val drive: Float = 0f,          // мягкое насыщение
    val hiss: Float = 0f,           // шум плёнки
    val crackle: Float = 0f,        // вероятность щелчка винила на сэмпл
    val echoMs: Float = 0f,
    val echoFeedback: Float = 0f,
    val echoMix: Float = 0f,
    val reverbRoom: Float = 0f,     // 0..1 размер помещения
    val reverbMix: Float = 0f,      // 0..1 громкость реверберации
    val autoPan: Boolean = false,   // вращение звука вокруг головы (8D)
    val outGain: Float = 1f,
) {
    val isBypass: Boolean get() = this == NONE

    companion object {
        val NONE = FxParams()
    }
}

enum class SoundStyle(
    val title: String,
    val icon: String,
    val hint: String,
    val fx: FxParams,
    val speed: Float = 1f,
    val pitch: Float = 1f,
) {
    ORIGINAL("Оригинал", "🎧", "Без обработки", FxParams.NONE),

    RETRO(
        "Ретро", "📼", "Магнитофон + винил: lo-fi, шипение, потрескивание",
        FxParams(
            wobbleHz = 0.8f, wobbleMs = 1.6f,
            rateDiv = 3f, bits = 8,
            hpHz = 90f, lpHz = 5200f, lpStages = 2,
            drive = 0.8f,
            hiss = 0.004f, crackle = 0.0004f,
            reverbRoom = 0.2f, reverbMix = 0.1f,
            outGain = 0.95f,
        ),
    ),

    ECHO(
        "Эхо", "🔊", "Повторы с затуханием",
        FxParams(echoMs = 360f, echoFeedback = 0.5f, echoMix = 0.55f),
    ),

    HALL(
        "Зал", "🏛️", "Реверберация большого зала",
        FxParams(reverbRoom = 0.6f, reverbMix = 0.55f),
    ),

    CAVE(
        "Пещера", "🕳️", "Длинное эхо и гулкая реверберация",
        FxParams(
            echoMs = 520f, echoFeedback = 0.45f, echoMix = 0.4f,
            reverbRoom = 0.95f, reverbMix = 0.65f,
            lpHz = 6000f,
        ),
    ),

    BASS(
        "Бас-буст", "🥁", "Усиленные низы",
        FxParams(bassGain = 1.6f, drive = 0.4f, outGain = 0.8f),
    ),

    PHONE(
        "Телефон", "📞", "Узкая полоса, как в трубке",
        FxParams(hpHz = 400f, lpHz = 3200f, lpStages = 2, drive = 1.0f, outGain = 1.1f),
    ),

    UNDERWATER(
        "Под водой", "🌊", "Приглушённый звук с плавающей высотой",
        FxParams(
            lpHz = 900f, lpStages = 2,
            wobbleHz = 0.35f, wobbleMs = 5f,
            reverbRoom = 0.5f, reverbMix = 0.3f,
        ),
    ),

    EIGHT_D(
        "8D", "🌀", "Звук кружит вокруг головы (лучше в наушниках)",
        FxParams(autoPan = true, reverbRoom = 0.4f, reverbMix = 0.25f),
    ),

    NIGHTCORE(
        "Nightcore", "⚡", "Быстрее и выше",
        FxParams.NONE, speed = 1.25f, pitch = 1.25f,
    ),

    SLOWED(
        "Slowed + Reverb", "🌙", "Медленнее и ниже + реверберация",
        FxParams(reverbRoom = 0.8f, reverbMix = 0.5f),
        speed = 0.85f, pitch = 0.85f,
    ),
}
