@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.lain.engine.data

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.modules.overwriteWith
import kotlinx.serialization.serializer

internal inline fun <reified T> Cbor.decodeWithPersistentIds(bytes: ByteArray): T =
    decodeWithPersistentIds(serializer<T>(), bytes)

internal fun <T> Cbor.decodeWithPersistentIds(serializer: DeserializationStrategy<T>, bytes: ByteArray): T {
    return try {
        decodeFromByteArray(serializer, bytes)
    } catch (current: SerializationException) {
        val legacy = Cbor(this) {
            serializersModule = this@decodeWithPersistentIds.serializersModule.overwriteWith(LEGACY_PERSISTENT_ID_SERIALIZERS)
        }
        try {
            legacy.decodeFromByteArray(serializer, bytes)
        } catch (failure: SerializationException) {
            failure.addSuppressed(current)
            throw failure
        }
    }
}
