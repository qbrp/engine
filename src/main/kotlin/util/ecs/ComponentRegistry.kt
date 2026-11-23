package org.lain.engine.util.ecs

import org.lain.cyberia.ecs.Component
import org.lain.cyberia.ecs.ComponentType
import org.lain.cyberia.ecs.ComponentTypeProvider
import org.lain.cyberia.ecs.KClassComponentTypeProvider
import org.lain.engine.script.CoreScriptComponents
import org.lain.engine.script.EngineId
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.ScriptComponent
import org.lain.engine.script.ScriptComponentId
import kotlin.reflect.KClass

data class ComponentMeta(val savable: Boolean, val networking: Boolean)

object CommonComponentTypeProvider : ComponentTypeProvider {
    override fun componentTypeOf(component: Component): ComponentType<out Component> {
        return if (component is ScriptComponent) {
            component.type
        } else {
            ComponentTypeRegistry.componentTypeOf(component::class)
        }
    }
}

object ComponentTypeRegistry : KClassComponentTypeProvider {
    private val entriesByClassName =
        HashMap<String, Entry<out Component>>()

    private val entriesByTypeId =
        HashMap<String, Entry<out Component>>()

    private object ComponentTypes :
        ClassValue<IndexedComponentType<out Component>>() {

        override fun computeValue(
            type: Class<*>
        ): IndexedComponentType<out Component> {
            val className = type.kotlin.qualifiedName
                ?: error("Component class cannot be anonymous")

            return entriesByClassName[className]?.type
                ?: error("Component type $className is not registered")
        }
    }

    val count: Int
        get() = entriesByTypeId.size

    fun get(id: String): Entry<out Component>? {
        return entriesByTypeId[id]
    }

    fun isRegistered(kClass: KClass<out Component>): Boolean {
        val className = kClass.qualifiedName ?: return false
        return entriesByClassName.containsKey(className)
    }

    inline fun <reified T : Component> registerComponent(
        id: String,
        isSavable: Boolean = false,
        isNetworking: Boolean = false,
        replicationClass: KClass<out Component>? = if (isSavable || isNetworking) T::class else null,
    ) {
        registerComponent(
            T::class,
            ComponentMeta(isSavable, isNetworking),
            id,
            replicationClass
        )
    }

    fun registerComponent(
        kClass: KClass<out Component>,
        meta: ComponentMeta,
        id: String,
        replicationClass: KClass<out Component>? = if (meta.savable || meta.networking) kClass else null
    ) {
        require(EngineId(id).full == id) { "Component id must include a namespace: $id" }
        registerComponent(
            kClass,
            EngineComponentType(id, meta),
            meta,
            replicationClass
        )
    }

    fun registerComponent(
        kClass: KClass<out Component>,
        type: IndexedComponentType<out Component>,
        meta: ComponentMeta,
        replicationClass: KClass<out Component>? = if (meta.savable || meta.networking) kClass else null
    ) {
        val className = kClass.qualifiedName ?: error("Component class cannot be anonymous")

        check(className !in entriesByClassName) { "Component class $className is already registered" }
        val entry = registerComponentType(type, meta, replicationClass)
        entriesByClassName[className] = entry
    }

    // Динамические типы регистрируются по id, без привязки к Kotlin-классу.
    fun <T : Component> registerComponentType(
        type: IndexedComponentType<T>,
        meta: ComponentMeta,
        replicationClass: KClass<out Component>? = null,
    ): Entry<T> {
        require(EngineId(type.id).full == type.id) { "Component id must include a namespace: ${type.id}" }
        check(type.id !in entriesByTypeId) { "Component id ${type.id} is already registered" }
        val entry = Entry(type, meta)
        SerializationRegistry.register(type.id, replicationClass)
        entriesByTypeId[type.id] = entry
        return entry
    }

    fun listEntries() = entriesByClassName.entries.toList()
    fun listTypeEntries() = entriesByTypeId.values.toList()

    override fun <T : Component> componentTypeOf(
        kClass: KClass<T>
    ): IndexedComponentType<T> {
        @Suppress("UNCHECKED_CAST")
        return ComponentTypes.get(kClass.java) as IndexedComponentType<T>
    }

    data class Entry<T : Component>(
        val type: IndexedComponentType<T>,
        val meta: ComponentMeta
    )
}

fun getKotlinComponentTypeEntries() = ComponentTypeRegistry.listTypeEntries().map { it.type to it.meta }

fun lookupComponentType(id: String, namespacedStorage: CompiledNamespaces): ComponentType<*>? {
    return ComponentTypeRegistry.get(id)?.type
        ?: ScriptComponentId(EngineId(id)).let { scriptComponentId ->
            namespacedStorage.components[scriptComponentId]
                ?: CoreScriptComponents.get(scriptComponentId)
        }
}
