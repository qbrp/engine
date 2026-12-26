package org.lain.engine.script.lua

import org.lain.engine.EngineSimulation
import org.lain.engine.data.Variant
import org.lain.engine.item.toItemPrefabId
import org.lain.engine.player.EnginePlayer
import org.lain.engine.render.scene.RenderSceneAccess
import org.lain.engine.script.*
import org.lain.engine.script.compilation.*
import org.lain.engine.script.lua.compilation.*
import org.lain.engine.script.lua.library.*
import org.lain.engine.script.lua.library.ecs.*
import org.lain.engine.script.lua.library.text.ClickEventUserdataType
import org.lain.engine.script.lua.library.text.DynamicUserdataType
import org.lain.engine.script.lua.library.text.FragmentUserdataType
import org.lain.engine.script.lua.library.text.HoverEventUserdataType
import org.lain.engine.script.lua.library.text.LiteralUserdataType
import org.lain.engine.script.lua.library.text.TextLibrary
import org.lain.engine.script.lua.library.text.TextNodeUserdataType
import org.lain.engine.script.lua.library.text.TextStyleUserdataType
import org.lain.engine.script.lua.library.text.SpannedTextUserdataType
import org.lain.engine.script.lua.library.text.SpannableTextUserdataType
import org.lain.engine.util.file.FileSystem
import org.lain.engine.world.World
import org.luaj.vm2.*
import org.luaj.vm2.lib.jse.JsePlatform
import java.util.IdentityHashMap

open class LuaScriptEngine(
    val dependencies: Dependencies,
    val entrypoint: ScriptSource,
) : ScriptEngine {
    init {
        require(entrypoint.exists()) { "Входной скрипт сервера по директроии $entrypoint не найден" }
    }

    //TODO: сделать счётчик не ручным, а привязать его условно к классу TickCounter
    // к симуляции лучше не привязывать, ибо как я заметил, страдают тесты
    var ticks = 0L

    override fun tickEndTick() {
        ticks++
    }

    private var initialized = false
    private var reloadFunction: LuaFunction? = null
    var runtimeDependencies: RuntimeDependencies? = null
        private set
    val namespacedStorage get() = dependencies.namespacesStorage
    val scriptSerialization = LuaScriptSerializerRegistry(this)
    val globals get() = dependencies.globals
    val scriptsPath get() = dependencies.scriptsPath

    internal val mutableMapUserdataType: LuaType<LuaMutableMapAccess, LuaUserdata> = LuaMutableMapUserdataType()
    internal val listUserdataType: LuaType<LuaListAccess, LuaUserdata> = LuaListUserdataType()
    internal val mutableListUserdataType: LuaType<LuaMutableListAccess, LuaUserdata> = LuaMutableListUserdataType()
    internal val queueUserdataType: LuaType<LuaQueueAccess, LuaUserdata> = LuaQueueUserdataType()
    val logger = LoggerTable()

    val idLibrary = IdLibrary(this)
    val vec2Library = Vec2Library(this)
    val vec3Library = Vec3Library(this)
    val componentStateUserdataType = ComponentStateUserdataType()
    val massUserdataType = MassUserdataType()
    val itemNameUserdataType = ItemNameUserdataType()
    val voicePropertiesUserdataType = VoicePropertiesUserdataType()
    val voiceImageUserdataType = VoiceImageUserdataType()
    val componentLibrary = ComponentLibrary(namespacedStorage, false, this)

    val playerMetaTable: LuaTable = PlayerMetaTable()
    val worldUserdataType = WorldUserdataType()
    val sceneUserdataType = createSceneUserdataType()
    val entityMetaTable: LuaTable = EntityMetaTable()
    val playerInventoryMetaTable: LuaTable = PlayerInventoryMetaTable()
    val playerModeMetaTable = PlayerModeMetaTable()
    val playerPhysicsMetaTable = PlayerPhysicsMetaTable()
    val playerInputMetaTable = PlayerInputMetaTable()
    val playerMovementStatusMetaTable = MovementStatusMetaTable()
    val playerVelocityMetaTable = PlayerVelocityMetaTable()
    val entityRpcReceiverMetaTable: LuaTable = EntityRpcReceiverMetaTable()
    val entityRpcMessageMetaTable: LuaTable = EntityRpcMessageMetaTable()
    val entityRpcQueueMetaTable: LuaTable = EntityRpcQueueMetaTable()
    val voxelMetaUserdataType = VoxelMetaUserdataType()
    val moduleFileMetaTable = ModuleFileUserdataType()
    val moduleFolderMetaTable = ModuleFolderUserdataType()
    val moduleUserdataType = ModuleUserdataType()
    val reportsCollectorUserdataType = ReportsCollectorUserdataType()
    val entityRefUserdataType = EntityRefUserdataType()
    val usingItemUserdataType = UsingItemUserdataType()
    val instantUserdataType = InstantUserdataType()
    val zonedDateTimeUserdataType = ZonedDateTimeUserdataType()
    val zoneUserdataType = ZoneUserdataType()
    val acousticResultType = AcousticResultType()
    val colorUserdataType = ColorUserdataType()
    val endpointUserdataType = createEndpointUserdataType()
    val chatPipelineUserdataType = ChatPipelineUserdataType()
    val textNodeUserdataType = TextNodeUserdataType()
    val literalUserdataType = LiteralUserdataType()
    val fragmentUserdataType = FragmentUserdataType()
    val dynamicUserdataType = DynamicUserdataType()
    val textStyleUserdataType = TextStyleUserdataType()
    val spannedTextUserdataType = SpannedTextUserdataType()
    val spannableTextUserdataType = SpannableTextUserdataType()
    val clickEventUserdataType = ClickEventUserdataType()
    val hoverEventUserdataType = HoverEventUserdataType()

    private val worldTables = IdentityHashMap<World, LuaUserdata>()
    private val playerTables = IdentityHashMap<EnginePlayer, LuaUserdata>()
    private val sceneTables = IdentityHashMap<RenderSceneAccess, LuaUserdata>()
    private val worldsL = LuaTable()

    fun getOrCreatePlayerValue(player: EnginePlayer): LuaUserdata =
        playerTables.getOrPut(player) {
            LuaUserdata(player).apply { setmetatable(playerMetaTable) }
        }

    override fun removePlayer(player: EnginePlayer) {
        playerTables.remove(player)
    }

    fun getOrCreateWorldValue(world: World): LuaUserdata =
        worldTables.getOrPut(world) {
            worldUserdataType.newInstance(LuaWorld(world, this))
        }

    fun getOrCreateSceneValue(scene: RenderSceneAccess): LuaUserdata =
        sceneTables.getOrPut(scene) {
            sceneUserdataType.newInstance(scene)
        }

    fun removeWorld(world: World) {
        playerTables.keys.removeIf { it.world === world }
        val worldTable = worldTables.remove(world) ?: return
        val key = world.id.value.luaStr()
        if (worldsL.rawget(key) === worldTable) worldsL.rawset(key, NIL)
    }

    fun removeScene(scene: RenderSceneAccess) {
        sceneTables.remove(scene)
    }

    fun clearScenes() {
        sceneTables.clear()
    }

    val engineTable = luaTable {
        "SCRIPTS_PATH"(scriptsPath)
        "MODULES_PATH"(FileSystem.modules.path)
        "player"(playerMetaTable)
        "world"(worldUserdataType.metaTable)
        "entity"(entityMetaTable)
        "logger"(logger)
        "vec2"(vec2Library.library)
        "vec3"(vec3Library.library)
        "id"(idLibrary.library)
        "component"(componentLibrary.library)
        "modules"(ModulesTable(dependencies.moduleManager))
        "reports_collector"(reportsCollectorUserdataType.metaTable)
        "time"(TimeLibraryTable())
        "color"(ColorLibrary())
        "text"(TextLibrary())
        "uuid"(UuidLibrary())
        "callback_types"(dependencies.callbackTypes.toLuaTable { it.id.luaStr() })
    }

    override fun loadWorld(world: World) {
        worldsL[world.id.value.luaStr()] = getOrCreateWorldValue(world)
    }

    open fun setupTables() {
        globals[ENGINE_TABLE] = engineTable
    }

    open fun setup() {
        if (initialized) error("Контекст Lua уже инициализирован")
        globals.setupScriptPackageSearcher()
        globals["string"]["lowercase_first"] = oneArgFunction { string ->
            string.tojstring().replaceFirstChar { it.lowercase() }.luaStr()
        }

        setupTables()
        initialized = true
    }

    protected open fun createEndpointUserdataType() = ServerEndpointUserdataType()

    protected open fun createSceneUserdataType() = SceneUserdataType()

    context(context: CompilationContext)
    protected fun runEntrypoint(): LuaValue {
        val result = globals.loadScript(entrypoint).call(
            CompilationContextTable(context)
        )
        reloadFunction = engineTable["reload_script"].nullable()?.checkfunction()
        return result
    }

    open fun setupGame(dependencies: RuntimeDependencies) {
        runtimeDependencies = dependencies
        engineTable["worlds"] = worldsL
        componentLibrary.setupSimulation()
    }

    override fun onCompiled(contents: CompiledContents) {
        engineTable["contents"] = ContentsTable(contents)
    }

    override fun tickPhase(phase: SystemPhase, world: World) {
        world.pushAttributesLua()
        phase.tick(world)
        world.pullAttributesLua()
    }

    override fun tickPush(world: World) {
        world.tickNetworkingLibrary()
        world.pushInteractionComponents()
    }

    override fun tickPull(world: World) = with(world) {
        clearEntityRpcMessages()
        pullUsingItem()
        pullLights()
        pullVoxelDoor()
    }

    override fun tickVerbLookup(world: World) {
        world.collectPulledInteractionVerbs()
    }

    override fun setupPlayer(player: EnginePlayer) = with(player.world) {
        player.setupLuaScriptComponents()
    }

    override fun reloadScript(moduleName: String) {
        reloadFunction?.call(moduleName.luaStr()) ?: globals.loadfile(moduleName)
    }

    override fun updateModules(modules: Modules) {
        engineTable["modules"] = ModulesTable(dependencies.moduleManager)
    }

    context(context: CompilationContext)
    override fun compileBuildDraft(): BuildDraft {
        val buildL = try {
            runEntrypoint().checktable()
        } catch (e: LuaError) {
            context.exceptions.abort(
                CompilationDiagnostic(
                    severity = CompilationDiagnosticSeverity.FATAL,
                    message = e.message ?: "Неизвестная ошибка Lua",
                    phase = CompilationPhase.INSTALL
                )
            )
        }
        val namespaces = buildL.get("namespaces").nullable()?.checktable()
            ?.toList { it.checktable() }
            ?.mapNotNull { namespace ->
                compiledNamespacesList(namespace)
            }
            ?.toMap()
            ?: emptyMap()
        val callbacks = buildL.get("listeners").nullable()?.checktable()
            ?.retrieveCallbacks(context.settings.callbackTypes)
            ?: emptyMap()

        val phases = compileTickPhasesDraft(buildL)

        val inventoryTabEntries = buildL.get("inventory_tab").nullable()?.checktable()
            ?.let {
                it["entries"].checktable().toList {
                    InventoryTab.Entry(
                        it["prefab_id"].resolveIdReference().toItemPrefabId(),
                        it["tooltip"]?.nullable()?.checktable()?.toList { it.tojstring() } ?: emptyList()
                    )
                }
            }
            ?: emptyList()

        return BuildDraft(
            callbacks = callbacks,
            namespaces = namespaces,
            phases = phases,
            inventoryTab = InventoryTab(inventoryTabEntries),
        )
    }

    override fun createScriptComponent(value: Variant, type: ScriptComponentType): ScriptComponent {
        return LuaScriptComponent(value.toLuaValue(), type, this)
    }

    data class Dependencies(
        val globals: Globals,
        val namespacesStorage: CompiledContentsAccess,
        val dataStorage: LuaDataStorage,
        val moduleManager: ModuleManager,
        val callbackTypes: List<CallbackType<*, *>> = CallbackType.typeList,
        val scriptsPath: String = FileSystem.scripts.path,
    )

    data class RuntimeDependencies(
        val simulation: EngineSimulation
    )

    companion object {
        val ENGINE_TABLE = "engine"
        fun globals(): Globals = JsePlatform.debugGlobals()
    }
}
