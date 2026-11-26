package org.lain.engine.client.render

import org.lain.engine.client.mc.MinecraftClient
import org.lwjgl.glfw.GLFW

class Window {
    private val client = MinecraftClient
    private val window
        get() = client.window

    val widthDp: Float
        get() = client.window.guiScaledWidth.toFloat()
    val heightDp: Float
        get() = client.window.guiScaledHeight.toFloat()
    val scale: Float
        get() = client.window.guiScale.toFloat()

    fun isMinimized(): Boolean {
        val handle = window.window
        return GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == 1
    }
}
