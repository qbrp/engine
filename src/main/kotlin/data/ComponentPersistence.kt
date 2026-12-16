@file:OptIn(ExperimentalSerializationApi::class)
package org.lain.engine.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import org.lain.cyberia.ecs.componentTypeOf
import org.lain.engine.script.toScriptComponentId
import org.lain.engine.util.ecs.ComponentSerializerRegistry

private val CBOR = Cbor { ignoreUnknownKeys = true }

fun ComponentPayload.encode(): ByteArray = CBOR.encodeToByteArray(this)

fun decodeComponentPayload(array: ByteArray, id: RawEngineId): ComponentPayload {
    return try {
        CBOR.decodeFromByteArray<ComponentPayload>(array)
    } catch (currentFormatException: Exception) {
        try {
            decodeLegacyComponentPayload(array, id)
        } catch (legacyFormatException: Exception) {
            legacyFormatException.addSuppressed(currentFormatException)
            throw legacyFormatException
        }
    }
}

fun ComponentPayload.decode(id: RawEngineId): ComponentSnapshot = when (this) {
    is ComponentPayload.Kotlin -> {
        val componentId = id.migrate()
        val entry = ComponentSerializerRegistry.get(componentId.id)
            ?: error("Serialization entry for component type $id does not exist")
        val serializer = entry.serializer
            ?: error("Serializer for component type $id is not registered")
        ComponentSnapshot.Kotlin(
            CBOR.decodeWithPersistentIds(serializer, cbor.array)
        )
    }

    is ComponentPayload.Script.Inline -> {
        ComponentSnapshot.Script(id.parse().toScriptComponentId(), value)
    }

    is ComponentPayload.Script.Cbor -> {
        ComponentSnapshot.Script(
            id.parse().toScriptComponentId(),
            CBOR.decodeFromByteArray<Variant>(cbor.array)
        )
    }
}

fun ComponentSnapshot.Script.toJsonComponentPayload(): ComponentPayload.Script.Inline =
    ComponentPayload.Script.Inline(value)

fun ComponentSnapshot.serializeToComponentPayload(): ComponentPayload = when (this) {
    is ComponentSnapshot.Script -> ComponentPayload.Script.Cbor(
        ComponentByteArray(CBOR.encodeToByteArray<Variant>(value))
    )

    is ComponentSnapshot.Kotlin<*> -> {
        val id = componentTypeOf(component).id
        val entry = ComponentSerializerRegistry.get(id)
            ?: error("Serialization entry for component type $id does not exist")
        val serializer = entry.serializer
            ?: error("Serializer for component type $id is not registered")
        ComponentPayload.Kotlin(
            ComponentByteArray(
                CBOR.encodeToByteArray(
                    serializer,
                    component
                )
            )
        )
    }
}
