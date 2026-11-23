package org.lain.engine.test.lua

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.item.ItemId
import org.lain.engine.script.CallbackType
import org.lain.engine.script.ContentType
import org.lain.engine.script.EngineId
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.NamespaceId
import org.lain.engine.script.PhaseStep
import org.lain.engine.script.SInt
import org.lain.engine.script.SNumber
import org.lain.engine.script.Script
import org.lain.engine.script.ScriptComponentId
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.ScriptId
import org.lain.engine.script.ScriptSystemId
import org.lain.engine.script.ScriptValue
import org.lain.engine.script.SystemSide
import org.lain.engine.script.compilation.CompilationOutcome
import org.lain.engine.script.compilation.CompilationPhase
import org.luaj.vm2.LuaValue
import java.awt.Color

class LuaBuildCompilationTest : LuaScriptEngineTestBase() {
    @Test
    fun luaTableBuildsLinkedContentsWithoutComposer() {
        val lua = createLuaEngine("lua/build_direct.lua")

        val build = lua.compileContents().successOrThrow()
        val namespace = build.namespaces.namespaces.getValue(NamespaceId("lua_test"))

        val itemId = ItemId(EngineId("lua_test/item"))
        val item = namespace[ContentType.ITEM_PREFABS].getValue(itemId)
        assertEquals("Lua item", item.name)
        assertEquals(7, item.maxCount)
        assertEquals(EngineId("lua_test/model"), item.assets?.default)
        assertEquals(itemId, build.inventoryTab.entries.single().prefabId)
        assertEquals(listOf("First", "Second"), build.inventoryTab.entries.single().tooltipLines)
        assertEquals(
            listOf(
                ChatPipeline(ChatPipelineId("lua_test/speech"), "Speech", Color(12, 34, 56), 32),
                ChatPipeline(ChatPipelineId("lua_test/quiet"), "Quiet", Color(90, 80, 70, 128), null),
                ChatPipeline(ChatPipelineId("lua_test/emote"), "Emote", Color(255, 170, 0), null),
            ).associateBy { it.id },
            namespace[ContentType.CHAT_PIPELINES],
        )
        assertEquals(namespace[ContentType.CHAT_PIPELINES], build.namespaces.chatPipelines)

        val component = namespace[ContentType.COMPONENTS].getValue(ScriptComponentId(EngineId("lua_test/state")))
        assertEquals(true, component.meta.savable)
        assertEquals(true, component.meta.networking)

        val system = namespace[ContentType.SYSTEMS].getValue(ScriptSystemId(EngineId("lua_test/tick")))
        assertEquals(SystemSide.BOTH, system.side)
        assertEquals(listOf(component), system.query.map { it.componentType })
        assertEquals("Lua phase", build.phases.base.name)
        assertSame(system, (build.phases.base.steps.single() as PhaseStep.System).system)
        assertNotNull(build.callbacks?.of(CallbackType.WORLD_TICK))

        @Suppress("UNCHECKED_CAST")
        val script = namespace[ContentType.SCRIPTS].getValue(ScriptId(EngineId("lua_test/answer")))
            as Script<ScriptContext.ComponentMigration, ScriptValue>
        assertEquals(
            ExecutionResult.Success(SNumber(42.0)),
            script.execute(ScriptContext.ComponentMigration(SInt(40))),
        )
    }

    @Test
    fun composerCollectsChatPipelinesFromModuleDeclarations() {
        val lua = createLuaEngine("lua/build_chat_pipelines_composer.lua")
        val build = lua.compileContents().successOrThrow()

        val speech = ChatPipeline(ChatPipelineId("chat_test/speech"), "Speech", Color(12, 34, 56), null)
        val whisper = ChatPipeline(ChatPipelineId("other_test/whisper"), "Whisper", Color(90, 80, 70, 128), null)
        val first = build.namespaces.namespaces.getValue(NamespaceId("chat_test"))
        val second = build.namespaces.namespaces.getValue(NamespaceId("other_test"))
        assertEquals(mapOf(speech.id to speech), first[ContentType.CHAT_PIPELINES])
        assertEquals(mapOf(whisper.id to whisper), second[ContentType.CHAT_PIPELINES])
        assertEquals(mapOf(speech.id to speech, whisper.id to whisper), build.namespaces.chatPipelines)
    }

    @Test
    fun rootChatPipelinesProduceDiagnostic() {
        val lua = createLuaEngine("lua/build_chat_pipelines_root.lua")
        val outcome = assertInstanceOf(CompilationOutcome.Failure::class.java, lua.compileContents())
        val diagnostic = outcome.report.errors.single()

        assertEquals(ContentType.CHAT_PIPELINES, diagnostic.target?.kind)
        assertEquals("chat_pipelines", diagnostic.target?.localId)
    }

    @Test
    fun invalidChatPipelineColorsProduceCompilationDiagnostics() {
        for (case in 1..5) {
            val lua = createLuaEngine("lua/build_chat_pipelines_invalid.lua")
            lua.globals.set("chat_pipeline_case", LuaValue.valueOf(case))

            val outcome = assertInstanceOf(CompilationOutcome.Failure::class.java, lua.compileContents())
            val diagnostic = outcome.report.errors.single()
            assertEquals(CompilationPhase.COMPILATION, diagnostic.phase)
            assertEquals(ContentType.CHAT_PIPELINES, diagnostic.target?.kind)
            assertEquals(NamespaceId("lua_test"), diagnostic.namespace)
            assertEquals("lua_test/speech", diagnostic.target?.localId)
        }
    }

    @Test
    fun chatPipelineIdMustMatchItsNamespace() {
        val lua = createLuaEngine("lua/build_chat_pipelines_invalid.lua")
        lua.globals.set("chat_pipeline_case", LuaValue.valueOf(6))

        val outcome = assertInstanceOf(CompilationOutcome.Failure::class.java, lua.compileContents())
        val diagnostic = outcome.report.errors.single()
        assertEquals(CompilationPhase.VALIDATION, diagnostic.phase)
        assertEquals(ContentType.CHAT_PIPELINES, diagnostic.target?.kind)
        assertEquals(NamespaceId("lua_test"), diagnostic.namespace)
        assertEquals("speech", diagnostic.target?.localId)
    }

    @Test
    fun luaDiagnosticsResolveContentTypesAndPreserveOtherCategories() {
        val lua = createLuaEngine("lua/build_diagnostic_types.lua")
        val outcome = assertInstanceOf(CompilationOutcome.Failure::class.java, lua.compileContents())
        val targets = outcome.report.errors.mapNotNull { it.target }.associateBy { it.localId }

        assertSame(ContentType.CHAT_PIPELINES, targets.getValue("chat_pipeline").kind)
        assertSame(ContentType.CHAT_PIPELINES, targets.getValue("chat_pipelines").kind)
        assertSame(ContentType.PROGRESSION_ANIMATIONS, targets.getValue("progression_animations").kind)
        assertNull(targets.getValue("phase").kind)
        assertEquals("phase", targets.getValue("phase").kindName)
        assertNull(targets.getValue("custom_kind").kind)
        assertEquals("custom_kind", targets.getValue("custom_kind").kindName)
    }
}
