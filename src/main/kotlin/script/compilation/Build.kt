package org.lain.engine.script.compilation

import org.lain.engine.script.Callbacks
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.InventoryTab
import org.lain.engine.script.Namespace
import org.lain.engine.script.NamespaceId
import org.lain.engine.script.SystemPhase
import org.lain.engine.script.TickPhases
import org.lain.engine.util.file.FileSystem

data class Build(
    val namespaces: CompiledNamespaces,
    val callbacks: Callbacks?,
    val phases: TickPhases,
    val inventoryTab: InventoryTab,
    val time: Long,
) {
    fun log() {
        val registry = namespaces.registry
        val namespaces = namespaces.namespaces
        FileSystem.LOGGER.info(
            "Скомпилировано ${namespaces.count()} пространств имён {}",
            namespaces.keys.sortedBy { it.value }.joinToString(separator = ", "),
        )
        FileSystem.LOGGER.info(
            "Содержимое реестра: \n{}",
            registry.holders.joinToString(separator = "\n- ") { (contentType, entries) ->
                val name = contentType.displayName ?: contentType.id
                "$name: ${entries.count()}"
            }
        )
        FileSystem.LOGGER.info("Время компиляции: {} мс.", time)
    }
}
