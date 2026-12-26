package org.lain.engine.client.mc

import com.daqem.yamlconfig.api.config.IConfig
import com.daqem.yamlconfig.client.gui.screen.ConfigScreen
import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.world.InteractionResult
import org.lain.cyberia.ecs.requireComponent
import org.lain.engine.client.EngineClient
import org.lain.engine.client.control.*
import org.lain.engine.player.interaction.InputAction
import org.lain.engine.player.interaction.PlayerInput
import org.lwjgl.glfw.GLFW

fun isKeyDown(constant: Int) = InputConstants.isKeyDown(MinecraftClient.window.window, constant)

fun isControlDown() = isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL)

fun isAltDown() = isKeyDown(GLFW.GLFW_KEY_LEFT_ALT)

fun isShiftDown() = isKeyDown(GLFW.GLFW_KEY_LEFT_SHIFT)

class KeybindManager(
    private val category: String = "key.categories.engine",
    private val config: IConfig
) {
    private val gameplayCategory: String = "key.categories.engine_gameplay"
    private val utilCategory: String = "key.categories.engine_util"
    private val keybinds = mutableMapOf<KeybindId, EngineKeybind>()

    val attack = registerKeybinding(ATTACK, gameplayCategory)
    val takeOff = registerKeybinding(TAKE_OFF, gameplayCategory)

    private var baseAllowed = false
    private var basePressed = false
    private var useFailed = false

    fun resetUseInput() {
        baseAllowed = false
        basePressed = false
        useFailed = false
    }

    fun onUseItemResult(result: InteractionResult): InteractionResult {
        if (result == InteractionResult.FAIL) useFailed = true
        return result
    }

    fun onUseItemPassed() {
        if (useFailed) return
        baseAllowed = true
        basePressed = true
    }

    fun tickUseInput(engineClient: EngineClient) {
        val minecraft = MinecraftClient
        val session = engineClient.gameSession
        if (session == null || minecraft.screen != null || minecraft.overlay != null ||
            !minecraft.isWindowActive || minecraft.isPaused || !minecraft.mouseHandler.isMouseGrabbed ||
            minecraft.player?.isUsingItem != false || minecraft.player?.isHandsBusy != false ||
            minecraft.gameMode?.isDestroying != false
        ) {
            resetUseInput()
            return
        }

        // Между ванильными попытками с задержкой сохраняем удержание, но только после пропущенного действия.
        val held = minecraft.options.keyUse.isDown
        if (basePressed || baseAllowed && held) {
            with(session.world) {
                session.mainPlayer.entity.requireComponent<PlayerInput>().actions.add(InputAction.Base)
            }
        }
        basePressed = false
        if (!held) resetUseInput()
    }

    init {
        registerKeybinding(DEVELOPER_MODE, utilCategory)
        registerKeybinding(TOGGLE_PHOTO_MODE, utilCategory)
        registerKeybinding(PHOTO_MODE_CHAT_BUBBLE_VISIBILITY, utilCategory)
        registerKeybinding(ALLOW_SPEED_INTENTION_CHANGE)
        registerKeybinding(TOGGLE_CHAT_SPY)
        registerKeybinding(EXTEND_HAND, gameplayCategory)
        registerKeybinding(TOGGLE_CHAT_TYPING_INDICATOR)
        registerKeybinding(TOGGLE_INSPECTION)
        registerKeybinding(CONCENTRATION)
        registerKeybinding(SELECT_CHARACTER)

        registerKeybinding(
            KeybindSettings(
                name = "Настройки",
                id = KeybindId("options"),
                key = GLFW.GLFW_KEY_F7,
                onPress = { client ->
                    MinecraftClient.setScreen(
                        ConfigScreen(null, config)
                    )
                }
            )
        )
    }

    fun registerKeybinding(keybinding: KeybindSettings, category: String = this.category): EngineKeybind {
        val type = when (keybinding.isMouse) {
            true -> InputConstants.Type.MOUSE
            false -> InputConstants.Type.KEYSYM
        }
        val fabricKeybinding = KeyBindingHelper.registerKeyBinding(
            KeyMapping(
                keybinding.name,
                type,
                keybinding.key,
                category,
            )
        )
        return EngineKeybind(keybinding, fabricKeybinding)
            .also { keybinds[it.settings.id] = it }
    }


    fun tick(engineClient: EngineClient) {
        for ((id, keybind) in keybinds) {
            val settings = keybind.settings
            val modifiers = settings.modifiers
            val dev = settings.dev
            val requireWorld = settings.requireWorld

            if (dev && !engineClient.developerMode) continue
            if (MinecraftClient.level == null && requireWorld) continue
            if (modifiers.contains(KeyBindModifier.Control) && !isControlDown()) continue

            val isPressed = keybind.isPressed
            val wasPressed = keybind.wasPressed

            if (keybind.isPressed && !wasPressed) {
                settings.onPress(engineClient)
            }
            if (isPressed && wasPressed) {
                settings.onHold(engineClient)
            }
            if (!isPressed && wasPressed) {
                settings.onRelease(engineClient)
            }

            keybind.wasPressed = keybind.isPressed
        }

        engineClient.gameSession?.apply {
            val input = with(world) { mainPlayer.entity.requireComponent<PlayerInput>().actions }
            if (attack.isPressed) input.add(InputAction.Attack)
            if (takeOff.isPressed) input.add(InputAction.TakeOff)
        }
    }
}

@JvmInline
value class KeybindId(val value: String)

sealed class KeyBindModifier {
    object Control : KeyBindModifier()
}

typealias KeyBindHandler = (EngineClient) -> Unit

data class KeybindSettings(
    val name: String,
    val id: KeybindId,
    val key: Int,
    val isMouse: Boolean = false,
    val modifiers: List<KeyBindModifier> = listOf(),
    val dev: Boolean = false,
    val onPress: KeyBindHandler = {},
    val onHold: KeyBindHandler = {},
    val onRelease: KeyBindHandler = {},
    val requireWorld: Boolean = false,
)

data class EngineKeybind(
    val settings: KeybindSettings,
    val minecraft: KeyMapping,
) {
    var wasPressed = false
    val isPressed get() = minecraft.isDown
}
