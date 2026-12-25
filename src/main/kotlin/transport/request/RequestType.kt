@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.transport.request

import kotlinx.serialization.KSerializer
import kotlinx.serialization.protobuf.ProtoBuf
import org.lain.engine.data.polymorphicComponentSerializer
import kotlinx.serialization.modules.SerializersModule

class RequestType<T : Any, R : Any>(
    val id: String,
    val requestSerializer: KSerializer<T>,
    val responseSerializer: KSerializer<R>,
    val requireAuthorized: Boolean = true,
) {
    init {
        require(id.isNotBlank())
    }

    fun encodeRequest(value: T): ByteArray = requestFormat.encodeToByteArray(requestSerializer, value)
    fun decodeRequest(bytes: ByteArray): T = requestFormat.decodeFromByteArray(requestSerializer, bytes)
    fun encodeResponse(value: R): ByteArray = requestFormat.encodeToByteArray(responseSerializer, value)
    fun decodeResponse(bytes: ByteArray): R = requestFormat.decodeFromByteArray(responseSerializer, bytes)
}

private val requestFormat = ProtoBuf {
    serializersModule = SerializersModule { polymorphicComponentSerializer() }
}

class RemoteRequestException(val code: String, message: String) : Exception(message)

class RequestRejectedException(val code: String, message: String) : Exception(message)
