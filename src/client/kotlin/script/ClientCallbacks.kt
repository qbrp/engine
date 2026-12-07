package org.lain.engine.client.script

import org.lain.engine.script.CallbackType
import org.lain.engine.data.ListVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.Variant

object ClientCallbacks {
    val GAME_SESSION_LOAD = CallbackType<ClientScriptContext.GameSessionLoad, Nil>("game_session_load")
    val SHOWED_ITEM_TOOLTIP = CallbackType<ClientScriptContext.ItemTooltip, ListVariant>("show_item_tooltip")
    val TYPING_INDICATOR_ENTRY_RESOLVE =
        CallbackType<ClientScriptContext.TypingIndicatorEntryResolving, Variant>("typing_indicator_entry_resolve")

    fun list() = listOf(GAME_SESSION_LOAD, SHOWED_ITEM_TOOLTIP, TYPING_INDICATOR_ENTRY_RESOLVE)
}
