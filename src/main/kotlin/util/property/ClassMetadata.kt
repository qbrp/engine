package org.lain.engine.util.property

import org.lain.cyberia.ecs.EntityId
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.ObjectRef
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.decode
import org.lain.engine.script.EngineId
import org.lain.engine.util.Color
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.Vec2
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.EnumMap
import java.util.UUID
import kotlin.reflect.KClass
import org.lain.engine.data.Uuid as EngineUuid

enum class ClassKind {
    STRING, CHAR, INT, BOOL, DOUBLE, FLOAT, COLOR, UUID, ID, ENTITY_REF, VEC_3, VEC_2, INSTANT
}

typealias ClassStringify = (variant: Variant, decoded: Any?, shortDoubleFormatting: Boolean) -> String

data class ClassMetadataEntry<T : Any>(
    val kClass: KClass<T>,
    val kind: ClassKind,
    val toString: ClassStringify
) {
    fun format(variant: Variant, decoded: Any? = null, shortDoubleFormatting: Boolean = true): String {
        val value = decoded ?: when (variant) {
            is TaggedVariant -> runCatching { variant.decode() }.getOrNull()
            is ObjectRef -> variant.value
            else -> null
        }
        return toString(variant, value, shortDoubleFormatting)
    }
}

object ClassMetadata {
    private val byKClass = linkedMapOf<KClass<*>, ClassMetadataEntry<*>>()
    private val byKind = EnumMap<ClassKind, ClassMetadataEntry<*>>(ClassKind::class.java)

    init {
        register<String>(ClassKind.STRING) { variant, decoded, _ -> '"' + (decoded?.toString() ?: variant.text()) + '"' }
        register<Char>(ClassKind.CHAR) { variant, decoded, _ -> decoded?.toString() ?: variant.text() }

        val integer: ClassStringify = { variant, decoded, _ -> variant.number(decoded).toLong().toString() }
        register<Int>(ClassKind.INT, integer)
        register<Long>(ClassKind.INT, integer)
        register<Short>(ClassKind.INT, integer)
        register<Byte>(ClassKind.INT, integer)
        register<Boolean>(ClassKind.BOOL) { variant, decoded, _ ->
            (decoded as? Boolean ?: (variant.payload() as BoolVariant).value).toString()
        }
        register<Float>(ClassKind.FLOAT) { variant, decoded, short ->
            val value = variant.number(decoded).toFloat()
            if (short) "%.2f".format(value) else value.toString()
        }
        register<Double>(ClassKind.DOUBLE) { variant, decoded, short ->
            val value = variant.number(decoded).toDouble()
            if (short) "%.2f".format(value) else value.toString()
        }
        register<Color>(ClassKind.COLOR) { variant, decoded, _ ->
            val color = decoded as? Color ?: Color((variant.payload() as IntVariant).value.toInt())
            "#%08x".format(color.integer)
        }

        val text: ClassStringify = { variant, decoded, _ -> decoded?.toString() ?: variant.text() }
        register<UUID>(ClassKind.UUID, text)
        register<EngineUuid>(ClassKind.UUID, text)
        register<EngineId>(ClassKind.ID, text)
        register<Instant>(ClassKind.INSTANT) { variant, decoded, _ ->
            val value = decoded?.toString() ?: variant.text()
            runCatching {
                LocalDateTime.ofInstant(Instant.parse(value), ZoneId.systemDefault())
                    .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            }.getOrDefault(value)
        }
        register<EntityId>(ClassKind.ENTITY_REF) { _, decoded, _ ->
            val entity = decoded as EntityId
            "${entity.index}-${entity.generation}"
        }

        register<EVec3>(ClassKind.VEC_3) { _, decoded, _ ->
            val value = decoded as EVec3
            "[x: ${value.x}, y: ${value.y}, z: ${value.z}]"
        }

        register<Vec2>(ClassKind.VEC_2) { _, decoded, _ ->
            val value = decoded as Vec2
            "[x: ${value.x}, y: ${value.y}]"
        }
    }

    operator fun get(kClass: KClass<*>): ClassMetadataEntry<*>? = byKClass[kClass]
        ?: byKClass.values.firstOrNull { it.kClass.java.isAssignableFrom(kClass.java) }

    operator fun get(kind: ClassKind): ClassMetadataEntry<*> = byKind.getValue(kind)

    private inline fun <reified T : Any> register(kind: ClassKind, noinline toString: ClassStringify) {
        register(ClassMetadataEntry(T::class, kind, toString))
    }

    private fun <T : Any> register(entry: ClassMetadataEntry<T>) {
        byKClass[entry.kClass] = entry
        // У одного вида могут быть разные JVM-классы; первый задаёт общее форматирование.
        byKind.putIfAbsent(entry.kind, entry)
    }

}

private tailrec fun Variant.payload(): Variant = if (this is TaggedVariant) value.payload() else this

private fun Variant.text(): String = when (val value = payload()) {
    is StringVariant -> value.value
    is IdVariant -> value.value
    else -> error("Expected text, got $value")
}

private fun Variant.number(decoded: Any?): Number = decoded as? Number ?: when (val value = payload()) {
    is IntVariant -> value.value
    is NumVariant -> value.value
    else -> error("Expected number, got $value")
}
