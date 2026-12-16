package org.lain.engine.client.render.ui

import imgui.ImGui
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.client.render.EXCLAMATION
import org.lain.engine.client.render.EngineSprite
import org.lain.engine.script.CompiledContents
import org.lain.engine.script.ContentRegistry
import org.lain.engine.script.Namespace

class NamespaceBrowserWindow(private val contents: CompiledContents) : ImGuiWindow {
    override val title: String = "Браузер пространств имён"

    private val textures = MinecraftClient.textureManager
    private val exclamationAddress = address(EXCLAMATION)

    private fun address(sprite: EngineSprite) = textures.getTexture(sprite.path).id

    override fun render() {

    }

    private fun renderNamespace(namespace: Namespace) {
        val id = namespace.id.value
        val opened = ImGui.treeNodeEx("##$id")

        ImGui.sameLine()
        ImGui.image(exclamationAddress.toLong(), 16f, 16f)
        ImGui.sameLine()
        ImGui.text(id)

        if (opened) {
            //renderChildren()
            ImGui.treePop()
        }
    }
}