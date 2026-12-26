package org.lain.engine.client.chat

import kotlinx.serialization.Serializable
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.util.atomicObservable

@Serializable
sealed class TypingEndpoint {
    @Serializable
    data class Pipeline(val id: ChatPipelineId) : TypingEndpoint()
    @Serializable
    object Command : TypingEndpoint()
}

class TypingTracker(
    private val onStartTyping: () -> Unit,
    private val onEndTyping: () -> Unit
) {
    private var typingActivityTicks = 0
    private var endpoint: TypingEndpoint? = null
    var enabled by atomicObservable(true)

    fun endTyping() {
        typingActivityTicks = 0
        endpoint = null
        onEndTyping()
    }

    fun input(input: String, endpoint: TypingEndpoint) {
        if (input.isEmpty()) {
            endTyping()
            return
        }

        if (enabled) {
            typingActivityTicks = (typingActivityTicks + 20).coerceAtMost(120)
            if (typingActivityTicks > 20 && input.count() > 4) {
                if (this.endpoint != endpoint) {
                    this.endpoint = endpoint
                    onStartTyping()
                }
            }
        }
    }

    fun tick() {
        typingActivityTicks = (typingActivityTicks - 1).coerceAtLeast(0)
        if (endpoint != null && typingActivityTicks <= 0) {
            endpoint = null
            onEndTyping()
        }
    }
}