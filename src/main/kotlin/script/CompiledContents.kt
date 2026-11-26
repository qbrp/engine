package org.lain.engine.script

import kotlinx.serialization.Serializable
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.item.ItemId
import org.lain.engine.item.ItemPrefab
import org.lain.engine.player.EquipmentSlot
import org.lain.engine.player.EquipmentSlotId
import org.lain.engine.player.interaction.ProgressionAnimation
import org.lain.engine.player.interaction.ProgressionAnimationId
import org.lain.engine.script.compilation.Build
import org.lain.engine.script.compilation.NamespaceDraft
import org.lain.engine.server.EngineServer
import org.lain.engine.world.SoundEvent
import org.lain.engine.world.SoundEventId
import kotlin.collections.component1
import kotlin.collections.component2

interface CompiledContents : ContentRegistry

fun <K : Identifiable, V : Any> Map<NamespaceId, ContentRegistry>.collect(contentType: ContentType<K, V>): Map<K, V> {
    val entries = mutableMapOf<K, V>()
    forEach { (_, namespace) ->
        entries.putAll(namespace[contentType])
    }
    return entries
}

fun CompiledContentsAccess.loadBuild(build: Build) {
    update(build.namespaces.with(BuiltinNamespaces.all))
}