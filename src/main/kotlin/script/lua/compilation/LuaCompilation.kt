package org.lain.engine.script.lua.compilation

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineHotkey
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.data.Nil
import org.lain.engine.data.Variant
import org.lain.engine.player.EquipmentSlot
import org.lain.engine.player.EquipmentSlotId
import org.lain.engine.player.PlayerPart
import org.lain.engine.player.interaction.ProgressionAnimation
import org.lain.engine.player.interaction.ProgressionAnimationId
import org.lain.engine.script.*
import org.lain.engine.script.compilation.*
import org.lain.engine.script.lua.*
import org.lain.engine.script.lua.library.resolveIdReference
import org.lain.engine.script.lua.library.asColor
import org.lain.engine.script.Operation
import org.lain.engine.util.ecs.ComponentMeta
import org.lain.engine.script.toOperationId
import org.lain.engine.world.ESoundSource
import org.lain.engine.world.SoundEvent
import org.lain.engine.world.toSoundEventId
import org.lain.engine.world.toSoundId
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable

typealias CallbackRetrieveMap = Map<CallbackType<*, *>, Script<*, *>>

context(context: CompilationContext)
private inline fun <T> compileEntry(
    namespaceId: NamespaceId,
    kind: ContentType<*, *>,
    table: LuaTable,
    compile: () -> T
): T? {
    val idValue = table["id"]
    val localId = idValue.tojstring()

    return try {
        compile()
    } catch (e: LuaError) {
        context.exceptions.report(
            CompilationDiagnostic(
                severity = CompilationDiagnosticSeverity.ERROR,
                message = e.message ?: "Ошибка компиляции ${kind.alias}",
                phase = CompilationPhase.COMPILATION,
                namespace = namespaceId,
                target = CompilationDiagnosticTarget(kind, localId),
                cause = e.cause
            )
        )
        null
    }
}

context(context: CompilationContext, luaScriptEngine: LuaScriptEngine)
fun compiledNamespacesList(namespaceL: LuaTable): Pair<NamespaceId, NamespaceDraft>? {
    val namespaceId = try {
        NamespaceId(
            namespaceL.get("id").nullable()?.tojstring()
                ?: error("Значение id не указано или равно nil")
        )
    } catch (e: RuntimeException) {
        context.exceptions.report(
            CompilationDiagnostic(
                CompilationDiagnosticSeverity.ERROR,
                "Не удалось получить идентификатор таблицы пространства имён: ${e.message}",
                CompilationPhase.COMPILATION
            )
        )
        return null
    }

    return try {
        val itemsL = namespaceL.get("item_prefabs").nullable()?.checktable()
        val scriptsL = namespaceL.get("scripts").nullable()?.checktable()
        val componentsL = namespaceL.get("components").nullable()?.checktable()
        val operationsL = namespaceL.get("operations").nullable()?.checktable()
        val systemsL = namespaceL.get("systems").nullable()?.checktable()
        val endpointsL = namespaceL.get("endpoints").nullable()?.checktable()
        val soundEventsL = namespaceL.get("sound_events").nullable()?.checktable()
        val progressionAnimationsL = namespaceL.get("progression_animations").nullable()?.checktable()
        val equipmentSlotsL = namespaceL.get("equipment_slots").nullable()?.checktable()
        val chatPipelinesL = namespaceL.get("chat_pipelines").nullable()?.checktable()

        val namespace = NamespaceDraft()

        namespace.replace(
            ContentType.CHAT_PIPELINES,
            chatPipelinesL?.toList { it.checktable() }
                ?.mapNotNull { pipeline ->
                    compileEntry(namespaceId, ContentType.CHAT_PIPELINES, pipeline) {
                        val id = ChatPipelineId(pipeline["id"].resolveIdReference())
                        id to ChatPipeline(
                            id = id,
                            name = pipeline["name"].checkjstring(),
                            color = pipeline["color"].asColor(),
                            indicatorRange = pipeline["indicator_range"].nullable()?.checkint(),
                            default = pipeline["default"].nullable()?.toboolean() ?: false,
                            hotkey = pipeline["hotkey"].nullable()?.checktable()?.let { hotkeyL ->
                                ChatPipelineHotkey(
                                    hotkeyL["key"].checkint(),
                                    hotkeyL["modifier"].checkEnum()
                                )
                            }
                        )
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.ITEM_PREFABS,
            compileItemPrefabsLua(
                namespaceId,
                itemsL
                    ?.toList { it.checktable() } ?: emptyList()
            )
                .associateBy { it.id }
        )

        namespace.replace(
            ContentType.SCRIPTS,
            scriptsL?.toList { it.checktable() }
                ?.mapNotNull { script ->
                    compileEntry(
                        namespaceId,
                        ContentType.SCRIPTS,
                        script
                    ) {
                        val id = script.get("id")
                        val function = script.get("execute").checkfunction()
                        id.resolveIdReference().toScriptId() to LuaScript<ScriptContext, Variant>(
                            luaScriptEngine,
                            function
                        )
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.COMPONENTS,
            componentsL?.toList { it.checktable() }
                ?.mapNotNull { componentType ->
                    compileEntry(
                        namespaceId,
                        ContentType.COMPONENTS,
                        componentType
                    ) {
                        val componentId =
                            componentType.get("id").resolveIdReference().toScriptComponentId()
                        val isSavable = componentType.get("persistent").nullable()?.toboolean() ?: false
                        val isNetworking =
                            componentType.get("replicating").nullable()?.toboolean() ?: false
                        val version = componentType["version"].nullable()?.toint() ?: 0
                        val migrations = componentType["migrations"].nullable()?.checktable()
                            ?.toList { it.checkfunction() }
                            ?.map { LuaScript<ScriptContext.ComponentMigration, Variant>(luaScriptEngine, it) }
                            ?: emptyList()
                        componentId to ScriptComponentType(
                            componentId,
                            ComponentType(componentId.id),
                            ComponentMeta(isSavable, isNetworking),
                            version,
                            migrations
                        )
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.OPERATIONS,
            operationsL
                ?.toList { it.checktable() }
                ?.mapNotNull { operation ->
                    compileEntry(
                        namespaceId,
                        ContentType.OPERATIONS,
                        operation
                    ) {
                        val id = operation.get("id").resolveIdReference().toOperationId()
                        val script = LuaScript<ScriptContext.OperationExecution, Nil>(
                            luaScriptEngine,
                            operation.get("execute").checkfunction()
                        )
                        val name = operation.get("name")?.nullable()?.tojstring() ?: id.toString()
                        val inputs = operation.get("inputs")?.nullable()?.checktable()
                            ?.toList { it.checktable() }
                            ?.map { it.toOperationInput() } ?: emptyList()
                        val permission =
                            if (operation.get("permission")?.nullable()?.toboolean() == true) {
                                "operation.${id.toString().replace("/", ".")}"
                            } else {
                                null
                            }
                        id to Operation(id, name, script, inputs, permission = permission)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ScriptSystemDraft.CONTENT_TYPE,
            systemsL?.toList { it.checktable() }
                ?.mapNotNull { systemL ->
                    compileEntry(
                        namespaceId,
                        ContentType.SYSTEMS,
                        systemL
                    ) {
                        val id = systemL["id"].resolveIdReference().toScriptSystemId()
                        val script = LuaScript<ScriptContext.SystemEntityHandle, Variant>(
                            luaScriptEngine,
                            systemL["tick"].checkfunction()
                        )
                        val side = SystemSide.valueOf(systemL["side"].checkjstring().uppercase())
                        val query = systemL["query"].checktable()
                            .toList { it.resolveIdReference() }
                        id to ScriptSystemDraft(query, side, script)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.STATIC_ENDPOINTS,
            endpointsL?.toList { it.checktable() }
                ?.mapNotNull { endpointL ->
                    compileEntry(
                        namespaceId,
                        ContentType.STATIC_ENDPOINTS,
                        endpointL
                    ) {
                        val id = endpointL["id"].resolveIdReference().toStaticEndpointId()
                        val serverHandler = endpointL["server_handler"]?.nullable()?.let {
                            LuaScript<ScriptContext.ServerEndpointHandler, Variant>(luaScriptEngine, it.checkfunction())
                        }
                        val clientHandler = endpointL["client_handler"]?.nullable()?.let {
                            LuaScript<ScriptContext.ClientEndpointHandler, Variant>(luaScriptEngine, it.checkfunction())
                        }
                        id to StaticEndpoint(id, serverHandler, clientHandler)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.SOUND_EVENTS,
            soundEventsL?.toList { it.checktable() }
                ?.mapNotNull { soundEventL ->
                    compileEntry(
                        namespaceId,
                        ContentType.SOUND_EVENTS,
                        soundEventL
                    ) {
                        val id = soundEventL.get("id").resolveIdReference().toSoundEventId()
                        val sources = soundEventL.get("sources").checktable().toList {
                            val table = it.checktable()
                            ESoundSource(
                                table["id"].tojstring().toSoundId(),
                                table["volume"].nullable()?.tofloat() ?: 1f,
                                table["pitch"].nullable()?.tofloat() ?: 1f,
                                table["weight"].nullable()?.toint() ?: 1,
                                table["distance"].nullable()?.toint() ?: 16,
                                table["pitch_random"].nullable()?.tofloat() ?: 0f
                            )
                        }
                        id to SoundEvent(id, sources)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.PROGRESSION_ANIMATIONS,
            progressionAnimationsL?.toList { it.checktable() }
                ?.mapNotNull { animation ->
                    compileEntry(
                        namespaceId,
                        ContentType.PROGRESSION_ANIMATIONS,
                        animation
                    ) {
                        val id = ProgressionAnimationId(animation["id"].resolveIdReference())
                        val framesTable = animation["frames"].checktable()
                        val frameName = framesTable["name"].nullable()?.tojstring()
                        val frames = if (frameName == null) {
                            framesTable.toList { it.checkjstring() }
                        } else {
                            val count = framesTable["count"].checkint()
                            List(count) { index -> "$frameName${index + 1}" }
                        }
                        val text = animation["text"].checkjstring()
                        val success = animation["success"].nullable()?.tojstring() ?: text
                        id to ProgressionAnimation(frames, text, success)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespace.replace(
            ContentType.EQUIPMENT_SLOTS,
            equipmentSlotsL?.toList { it.checktable() }
                ?.mapNotNull { equipmentSlot ->
                    compileEntry(
                        namespaceId,
                        ContentType.EQUIPMENT_SLOTS,
                        equipmentSlot
                    ) {
                        val id = EquipmentSlotId(equipmentSlot["id"].resolveIdReference())
                        val name = equipmentSlot["name"].tojstring()
                        val part = PlayerPart.valueOf(equipmentSlot["part"].tojstring().uppercase())
                        val followsEyeHeight = equipmentSlot["follow_eye_height"].toboolean()
                        id to EquipmentSlot(id, name, followsEyeHeight, part)
                    }
                }
                ?.toMap()
                ?: emptyMap()
        )

        namespaceId to namespace
    } catch (e: DiagnosticException) {
        context.exceptions.report(
            e.toDiagnostic(
                DiagnosticContext(CompilationPhase.COMPILATION, namespaceId)
            )
        )
        null
    } catch (e: Exception) {
        context.exceptions.report(
            CompilationDiagnostic(
                severity = CompilationDiagnosticSeverity.ERROR,
                message = e.message
                    ?: "Не удалось скомпилировать пространство имён $namespaceId",
                phase = CompilationPhase.COMPILATION,
                namespace = namespaceId,
                cause = e
            )
        )
        null
    }
}

context(ctx: LuaScriptEngine)
fun LuaTable.retrieveCallbacks(
    callbackTypes: List<CallbackType<*, *>>,
): CallbackRetrieveMap {
    val table = this
    return callbackTypes.mapNotNull { type ->
        val script = table.get(type.id).nullable()?.checkfunction()
            ?.let { function -> LuaScript<ScriptContext, Variant>(ctx, function) }
            ?: return@mapNotNull null
        type to script
    }
        .toMap()
}
