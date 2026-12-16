package org.lain.engine.script.compilation

import kotlinx.serialization.Serializable
import org.lain.engine.script.*

class NamespaceDraft : MutableContentRegistry()

data class ScriptSystemDraft(
    val queryComponents: List<EngineId>,
    val side: SystemSide,
    val entityHandleScript: VoidScript<ScriptContext.SystemEntityHandle>,
) {
    companion object {
        val CONTENT_TYPE = ContentType<ScriptSystemId, ScriptSystemDraft>(
            ContentTypeId(EngineId("core/draft/systems")),
            "systems",
            ephemeral = true
        )
    }
}

@JvmInline
@Serializable
value class StaticEndpointId(val value: EngineId) : Identifiable {
    override val engineId: EngineId get() = value
}

fun EngineId.toStaticEndpointId() = StaticEndpointId(this)

data class SystemPhaseDraft(
    val name: String,
    val steps: List<PhaseStepDraft>
)

sealed class PhaseStepDraft {
    data class Phase(val phase: SystemPhaseDraft) : PhaseStepDraft()
    data class System(val system: ScriptSystemId) : PhaseStepDraft()
}

data class TickPhasesDraft(
    val attributes: SystemPhaseDraft?,
    val base: SystemPhaseDraft?,
    val afterVerbLookup: SystemPhaseDraft?,
)

data class BuildDraft(
    val namespaces: Map<NamespaceId, NamespaceDraft>,
    val callbacks: Map<CallbackType<*, *>, Script<*, *>>,
    val phases: TickPhasesDraft,
    val inventoryTab: InventoryTab,
)
