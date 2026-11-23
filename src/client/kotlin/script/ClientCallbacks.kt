package org.lain.engine.client.script

import org.lain.engine.script.CallbackType
import org.lain.engine.script.SList
import org.lain.engine.script.ScriptValue

object ClientCallbacks {
    val SHOWED_ITEM_TOOLTIP = CallbackType<ClientScriptContext.ItemTooltip, SList>("show_item_tooltip")
    val TYPING_INDICATOR_ENTRY_RESOLVE =
        CallbackType<ClientScriptContext.TypingIndicatorEntryResolving, ScriptValue>("typing_indicator_entry_resolve")

    fun list() = listOf(SHOWED_ITEM_TOOLTIP, TYPING_INDICATOR_ENTRY_RESOLVE)
}
