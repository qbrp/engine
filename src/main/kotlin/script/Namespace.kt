package org.lain.engine.script

import kotlinx.serialization.Serializable

@JvmInline
@Serializable
value class NamespaceId(val value: String) {
    init { require(!value.contains(" ")) { "Идентификатор содержит пробелы" } }

    fun append(part: String) = NamespaceId("$value/$part")

    override fun toString(): String {
        return value
    }
}

/**
 * # Пространство имён
 * Логическая единица структуры Engine, содержащий в себе любой возможный контент - звуки, предметы, компоненты, действия и т.д.
 * Структура пространств имён игрока должна совпадать с структурой сервера для разрешения войти
 */
data class Namespace(
    val id: NamespaceId,
    val registry: FrozenContentRegistry
) : ContentRegistry by registry {
    val contentHash by lazy {
        holders.asSequence()
            .filter { it.entries.isNotEmpty() }
            .associate { it.type.id to it.entries.keys }
            .hashCode()
    }
}
typealias NamespaceHashMap = Map<NamespaceId, Int>

interface CompiledContentsAccess : CompiledContents {
    fun get(): CompiledNamespaces
    fun update(storage: CompiledNamespaces)
}

class ThreadSafeCompiledContents(
    @Volatile var namespacedStorage: CompiledNamespaces,
) : CompiledContentsAccess {
    override val holders: Collection<ContentHolder<out Identifiable, out Any>>
        get() = namespacedStorage.holders

    override fun <K : Identifiable, V : Any> get(type: ContentType<K, V>): Map<K, V> =
        namespacedStorage[type]

    override fun get(): CompiledNamespaces = namespacedStorage

    override fun update(storage: CompiledNamespaces) {
        namespacedStorage = storage
    }
}

class CompiledNamespaces(
    val namespaces: Map<NamespaceId, Namespace> = emptyMap(),
    val registry: FrozenContentRegistry = FrozenContentRegistry.namespaced(namespaces)
) : CompiledContents, ContentRegistry by registry {
    val namespaceHashMap: NamespaceHashMap = namespaces.map { (id, namespace) -> id to namespace.contentHash }.toMap()

    fun with(namespaces: Map<NamespaceId, Namespace>) =
        CompiledNamespaces(this.namespaces + namespaces)
}
