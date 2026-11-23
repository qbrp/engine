package org.lain.engine.player

const val VOICE_BLIP_MAX_DELAY = 4f
const val VOICE_BLIP_MIN_DELAY = 0.6f

data class VoiceProperties(
    val speed: Float = 0.6f,
    val pitch: Float = 1.7f,
    val randomization: Float = 0.7f,
    val soundSet: String = "c3",
    val soundFrequency: Float = 0.9f,
    val volume: Float
) {
    val syllableDur
        get() = VOICE_BLIP_MAX_DELAY - speed * (VOICE_BLIP_MAX_DELAY - VOICE_BLIP_MIN_DELAY)

    companion object {
        fun fromImage(volume: Float, image: VoiceImage) = VoiceProperties(
            speed = image.speed,
            pitch = image.pitch,
            randomization = image.randomization,
            soundSet = image.preset,
            soundFrequency = image.frequency,
            volume = volume,
        )
    }
}
