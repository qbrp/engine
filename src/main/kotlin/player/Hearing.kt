package org.lain.engine.player

import kotlinx.serialization.Serializable
import org.lain.cyberia.ecs.Component
import org.lain.engine.chat.MessageSource
import org.lain.engine.chat.ProcessedServiceMessage
import java.util.*

@Serializable
data class Tinnitus(
    val trauma: Float,
    val duration: Int,
)

@Serializable
data class Hearing(
    var tinnitus: ActiveTinnitus? = null,
    var loss: Float = 0f
) : Component {
    @Serializable
    data class ActiveTinnitus(val tinnitus: Tinnitus, var elapsed: Int)
}

data class AcousticMessage(
    val message: ProcessedServiceMessage,
    val recipient: MessageSource.Player
)

data class AcousticMessageQueue(val messages: Queue<AcousticMessage>) : Component