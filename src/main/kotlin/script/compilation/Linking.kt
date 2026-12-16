package org.lain.engine.script.compilation

import org.lain.engine.data.Variant
import org.lain.engine.script.*
import org.lain.engine.script.lua.library.LuaComponentAccess
import org.lain.engine.script.lua.library.LuaComponentBindingId
import org.lain.engine.script.lua.library.LuaComponentBindingRegistry

internal data class LinkingSymbols(
    val scripts: Map<ScriptId, Script<ScriptContext, Variant>>,
    val components: Map<ScriptComponentId, ScriptComponentType>,
)

private fun LinkingSymbols.resolveComponentAccess(id: EngineId): LuaComponentAccess? {
    LuaComponentBindingRegistry.getOrNull(LuaComponentBindingId(id))?.let {
        return LuaComponentAccess.Native(it)
    }
    val scriptComponentId = id.toScriptComponentId()
    return (components[scriptComponentId] ?: CoreScriptComponents.get(scriptComponentId))
        ?.let { LuaComponentAccess.Script(it) }
}

internal fun CompilationReportBuilder.reportLinkingError(
    message: String,
    kind: ContentType<*, *>?,
    id: String,
    namespaceId: NamespaceId? = null,
    kindName: String = kind?.alias ?: "other",
) {
    report(
        CompilationDiagnostic(
            CompilationDiagnosticSeverity.ERROR,
            message,
            CompilationPhase.LINKING,
            namespace = namespaceId,
            target = CompilationDiagnosticTarget(kind, id, kindName)
        )
    )
}

context(namespaceId: NamespaceId)
internal fun CompilationReportBuilder.reportLinkingError(
    message: String,
    kind: ContentType<*, *>?,
    id: String,
    kindName: String = kind?.alias ?: "other",
) = reportLinkingError(message, kind, id, namespaceId, kindName)

context(context: CompilationContext)
internal fun NamespaceDraft.linkedNamespace(
    symbols: LinkingSymbols,
    id: NamespaceId,
): Namespace {
    replace(
        ContentType.SYSTEMS,
        get(ScriptSystemDraft.CONTENT_TYPE).mapNotNull { (systemId, system) ->
            val query = system.queryComponents.mapNotNull { componentId ->
                symbols.resolveComponentAccess(componentId)
                    ?: run {
                        context.exceptions.reportLinkingError(
                            "Используемый системой компонент $componentId не найден",
                            ContentType.SYSTEMS,
                            systemId.toString()
                        )
                        null
                    }
            }

            if (query.size != system.queryComponents.size) {
                return@mapNotNull null
            }

            systemId to ScriptSystem(
                systemId,
                query,
                system.side,
                system.entityHandleScript
            )
        }.toMap()
    )

    return Namespace(id, freeze())
}

context(context: CompilationContext)
internal fun BuildDraft.linkedNamespaces(): Map<NamespaceId, Namespace> {
    val scripts = namespaces.collect(ContentType.SCRIPTS)
    val components = namespaces.collect(ContentType.COMPONENTS)
    val symbols = LinkingSymbols(scripts, components)

    return namespaces.mapValues { (namespaceId, draft) ->
        draft.linkedNamespace(symbols, namespaceId)
    }
}

context(context: CompilationContext)
fun TickPhasesDraft.link(linkedNamespaces: Map<NamespaceId, Namespace>): TickPhases {
    val systems = linkedNamespaces.collect(ContentType.SYSTEMS)

    fun SystemPhaseDraft.toPhase(): SystemPhase {
        return SystemPhase(
            name,
            steps.mapNotNull {
                when (val draft = it) {
                    is PhaseStepDraft.System -> systems[draft.system]?.let { PhaseStep.System(it) } ?: run {
                        context.exceptions.reportLinkingError(
                            "Составляющая фазу система $it не найдена",
                            null,
                            it.toString(),
                            kindName = "phase"
                        )
                        null
                    }

                    is PhaseStepDraft.Phase -> PhaseStep.Phase(draft.phase.toPhase())
                }
            },
        )
    }


    return TickPhases(
        attributes?.toPhase() ?: SystemPhase(),
        base?.toPhase() ?: SystemPhase(),
        afterVerbLookup?.toPhase() ?: SystemPhase(),
    )
}
