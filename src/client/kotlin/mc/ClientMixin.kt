package org.lain.engine.client.mc

import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager
import net.minecraft.client.multiplayer.PlayerInfo
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.resources.PlayerSkin
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import org.joml.Matrix4f
import org.lain.cyberia.ecs.getComponent
import org.lain.cyberia.ecs.requireComponent
import org.lain.engine.client.render.item.TransformationRenderInstance
import org.lain.engine.client.render.item.resolveTooltip
import org.lain.engine.client.render.player.CharacterSkin
import org.lain.engine.client.render.player.getRenderNode
import org.lain.engine.client.render.ui.DiscordAuthorizationScreen
import org.lain.engine.client.render.ui.EngineTitleMenu
import org.lain.engine.client.render.ui.chat.legacy.ChatInputScreen
import org.lain.engine.client.resources.MeshModel
import org.lain.engine.client.util.getClientItem
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.item.EngineItem
import org.lain.engine.item.UNDEFINED_MODEL_ID
import org.lain.engine.item.Writable
import org.lain.engine.item.resolveItemAsset
import org.lain.engine.mc.ecs.ENGINE_ITEM_COMPONENT
import org.lain.engine.mc.ecs.ENGINE_ITEM_MODEL_COMPONENT
import org.lain.engine.mc.ecs.engine
import org.lain.engine.mc.engineId
import org.lain.engine.mc.replacePlayerMinecraftState
import org.lain.engine.player.EnginePlayer
import org.lain.engine.player.Hearing
import org.lain.engine.player.PlayerId
import org.lain.engine.player.interaction.processLeftClickInteraction
import org.lain.engine.player.require
import org.lain.engine.util.injectValue
import java.util.*

object ClientMixin {
    private val client by injectClient()
    private val minecraftClient by injectMinecraftClient()
    private val transformationRenderInstances = ArrayDeque<TransformationRenderInstance>()
    private var mainPlayerHearing: Hearing? = null
    var takeOffEquipPressed = false

    fun canCloseLevelLoadingScreen() = client.joinFlow?.canCloseLevelLoadingScreen ?: false

    fun joinState() = client.joinFlow?.state
    fun joinProgress() = client.joinFlow?.progress?.value?.get() ?: 0

    fun renderSpectatorPlayers() = client.gameSession?.photoMode?.showChatBubbles != false

    fun openEngineTitleMenu(fading: Boolean) {
        MinecraftClient.setScreen(EngineTitleMenu(fading, client))
    }

    fun onYamlConfigScreenClosed() {
        client.onOptionsUpdate()
    }

    fun setDiscordAuthorizationScreen() {
        MinecraftClient.setScreen(DiscordAuthorizationScreen(client))
    }

    fun getEngineClient() = client

    fun playPendingVoiceBlipSounds() {
        //client.gameSession?.chatLegacy?.voiceBlipManager?.playPendingSounds()
    }

    fun onDisconnect() {
        minecraftClient.onDisconnect()
    }

    fun onSetWorldProjectionMatrix() {
        transformationRenderInstances.clear()
    }

    fun pushTransformationRenderInstance(instance: TransformationRenderInstance) {
        transformationRenderInstances.addLast(instance)
    }

    fun pushEntityTransformationRenderInstance(entityId: UUID) {
        pushTransformationRenderInstance(TransformationRenderInstance.Entity(entityId))
    }

    fun popTransformationRenderInstance() {
        transformationRenderInstances.pollLast()
    }

    private fun transformationRenderInstance(itemStack: ItemStack): TransformationRenderInstance =
        transformationRenderInstances.peekLast() ?: TransformationRenderInstance.Stack(itemStack)

    private fun renderedModelId(itemStack: ItemStack, bakedModel: BakedModel): ResourceLocation? =
        // Scene props use a shared material stack without an Engine model id.
        (bakedModel as? MeshModel)?.properties?.model ?: getEngineItemModelId(itemStack)

    fun onBeforeRenderItem(
        itemStack: ItemStack,
        bakedModel: BakedModel,
        displayContext: ItemDisplayContext,
        leftHand: Boolean,
        projection: Matrix4f,
        view: Matrix4f,
        parent: Matrix4f,
    ) {
        client.gameSession?.transformationEdit?.beginItemRender(
            renderedModelId(itemStack, bakedModel),
            displayContext,
            leftHand,
            projection,
            view,
            parent,
            transformationRenderInstance(itemStack),
        )
    }

    fun onAfterRenderItem(
        itemStack: ItemStack,
        bakedModel: BakedModel,
        displayContext: ItemDisplayContext,
        leftHand: Boolean,
        model: Matrix4f,
    ) {
        client.gameSession?.transformationEdit?.endItemRender(
            renderedModelId(itemStack, bakedModel),
            displayContext,
            leftHand,
            model,
            transformationRenderInstance(itemStack),
        )
    }

    fun onBeforeRenderOutfit(
        modelId: ResourceLocation,
        projection: Matrix4f,
        view: Matrix4f,
        parent: Matrix4f,
        renderInstance: TransformationRenderInstance,
        mirrorX: Boolean,
    ) {
        client.gameSession?.transformationEdit?.beginOutfitRender(
            modelId,
            projection,
            view,
            parent,
            renderInstance,
            mirrorX,
        )
    }

    fun onAfterRenderOutfit(
        modelId: ResourceLocation,
        model: Matrix4f,
        renderInstance: TransformationRenderInstance,
        mirrorX: Boolean,
    ) {
        client.gameSession?.transformationEdit?.endOutfitRender(
            modelId,
            model,
            renderInstance,
            mirrorX,
        )
    }

    fun clearMessages() {
        client.gameSession?.chat?.clearMessages()
    }

    fun openChatInputScreen(initial: String) {
        createChatInputScreen(initial)?.let { MinecraftClient.setScreen(it) }
    }

    fun createChatInputScreen(initial: String): ChatInputScreen? =
        client.gameSession?.chat?.let { ChatInputScreen(it, initial) }

    fun getTooltip(engineItem: EngineItem, advanced: Boolean): List<String> {
        with(client.gameSession?.world ?: return emptyList()) {
            return engineItem.resolveTooltip(advanced)
        }
    }

    fun getWriteable(itemStack: ItemStack): Writable? {
        val gameSession = client.gameSession ?: return null
        return with(gameSession.world) { getEngineItem(itemStack)?.getComponent<Writable>() }
    }

    fun onBookClose(itemStack: ItemStack, writable: Writable, pages: List<String>) {
        val item = getEngineItem(itemStack) ?: return
        val gameSession = client.gameSession ?: return
        writable.contents = pages
        with(gameSession.world) {
            gameSession.handler.onWriteableContentsUpdate(
                item.requireComponent<PersistentIdComponent>().id,
                pages
            )
        }
    }

    fun editVolume(sound: SoundInstance, volume: Float, category: SoundSource): Float? {
        if (category == SoundSource.MUSIC || sound.isRelative && sound.attenuation == SoundInstance.Attenuation.NONE) return null
        if (sound.sound?.location?.path == "builtin/tinnitus") return null
        val loss = mainPlayerHearing?.loss ?: return null
        return volume * (1f - loss).coerceIn(0.01f, 1f)
    }

    fun onMainPlayerInstantiated(mainPlayer: EnginePlayer) {
        mainPlayerHearing = mainPlayer.require<Hearing>()
    }

    fun getPlayerSkinThreadSafe(player: PlayerInfo): PlayerSkin? {
        return getPlayerSkinThreadSafe(player.profile.id)
    }

    fun getPlayerSkinThreadSafe(uuid: UUID): PlayerSkin? {
        return client.gameSession?.skinSystem?.get(uuid)
    }

    fun getPlayerRenderNodeSkin(entity: AbstractClientPlayer): PlayerSkin? {
        return entity.getRenderNode()?.resolve()?.let {
            CharacterSkin(it.skinTexture, it.model)
        }
    }

    fun getPlayerRenderNodeScale(entity: AbstractClientPlayer): Float? {
        return entity.getRenderNode()?.resolve()?.scale
    }

    fun isWaitingForOnlinePlayer(uuid: UUID): Boolean {
        val onlinePlayers = client.gameSession?.onlinePlayers ?: return false
        return onlinePlayers.get(PlayerId(uuid)) == null
    }

    fun getEngineItemModel(
        itemStack: ItemStack,
        itemModelManager: FabricBakedModelManager,
        ignoreVanillaItems: Boolean = true
    ): BakedModel? {
        // если это не engine-предмет, забиваем на него
        if (!itemStack.has(ENGINE_ITEM_COMPONENT) && ignoreVanillaItems) {
            return null
        }
        val engineModel = itemStack.get(ENGINE_ITEM_MODEL_COMPONENT)?.let { itemModelManager.getModel(it) }
        return engineModel ?: itemModelManager.getModel(UNDEFINED_MODEL_ID)
    }

    fun getEngineItemModelId(itemStack: ItemStack): ResourceLocation? {
        itemStack.get(ENGINE_ITEM_MODEL_COMPONENT)?.let { return it }
        val gameSession = client.gameSession ?: return null
        val engineItem = itemStack.engine()?.getClientItem(gameSession) ?: return null
        return with(gameSession.world) { resolveItemAsset(engineItem)?.let { engineId(it) } }
    }

    fun getEngineItem(itemStack: ItemStack): EngineItem? {
        return client.gameSession?.let {
            itemStack.engine()?.getClientItem(it)
        }
    }

    fun predictItemLeftClickInteraction(): Boolean {
        val player = client.gameSession?.mainPlayer ?: return false
        return with(
            client.gameSession?.world ?: return false
        ) { processLeftClickInteraction(player) }
    }

    fun canBreakBlocks(): Boolean {
        val gameSession = client.gameSession ?: return false
        return with(gameSession.world) { !processLeftClickInteraction(gameSession.mainPlayer) }
    }

    fun onCursorStackSet(itemStack: ItemStack?) = client.gameSession?.let {
        val engineItem = if (itemStack?.isEmpty == true) {
            null
        } else {
            itemStack?.engine()?.getClientItem(it)
        }
        it.handler.onCursorItem(engineItem)
    }

    fun isEngineLoaded(): Boolean {
        val isPlayerInstantiated = client.gameSession?.mainPlayer != null
        return isPlayerInstantiated
    }

    fun onScroll(vertical: Float) {
        client.onScroll(vertical)
    }

    fun isScrollAllowed(): Boolean {
        val gameSession = client.gameSession ?: return true
        val changingSpeed = !gameSession.movementManager.locked
        val concentration = gameSession.inspection.concentration && gameSession.inspectionMode
        val changingPhotoModeZoom = gameSession.photoMode != null && (isControlDown() || isAltDown())
        return !changingSpeed && !concentration && !changingPhotoModeZoom
    }

    fun isCrosshairAttackIndicatorVisible() = client.options.crosshairIndicatorVisible

    fun isHotbarIndicatorsVisible() = client.options.crosshairIndicatorVisible

    fun onClientPlayerEntityInitialized(entity: AbstractClientPlayer) {
        replacePlayerMinecraftState(entity)
    }

    fun getCamera() = client.camera

    fun getZoom() = client.renderer.zoom

    fun requireAssetsCompilation() = client.assetCompilation ?: error("Компиляция ассетов не начата")

    fun onResourceReload() {
        client.startAssetCompilation()
    }

    fun getKeybindManager(): KeybindManager = injectValue()

    fun sendingMessageClosesChat() = client.options.chatInputSendClosesChat
}
