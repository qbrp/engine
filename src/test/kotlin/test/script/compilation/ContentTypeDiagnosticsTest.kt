package org.lain.engine.test.script.compilation

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.script.ContentType
import org.lain.engine.script.ContentTypeId
import org.lain.engine.script.EngineId
import org.lain.engine.script.InventoryTab
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.NamespaceId
import org.lain.engine.script.ScriptEngine
import org.lain.engine.script.compilation.BuildCompilationSettings
import org.lain.engine.script.compilation.BuildDraft
import org.lain.engine.script.compilation.CompilationContext
import org.lain.engine.script.compilation.NamespaceDraft
import org.lain.engine.script.compilation.TickPhasesDraft
import org.lain.engine.script.compilation.validateNamespaces

class ContentTypeDiagnosticsTest {
    @field:TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun namespaceValidationUsesTheHolderContentType() {
        val contentType = ContentType<ChatPipelineId, String>(
            ContentTypeId(EngineId("test/custom_type")),
            "custom_type",
        )
        val namespace = NamespaceDraft().apply {
            access(contentType)[ChatPipelineId(EngineId("other/example"))] = "value"
        }
        val build = BuildDraft(
            namespaces = mapOf(NamespaceId("test") to namespace),
            callbacks = emptyMap(),
            phases = TickPhasesDraft(null, null, null),
            inventoryTab = InventoryTab(emptyList()),
        )
        val context = CompilationContext(
            BuildCompilationSettings(
                scriptEngine = ScriptEngine.Dummy,
                moduleManager = ModuleManager(),
                compilationManifestFile = temporaryDirectory.resolve("compilation-manifest.json").toFile(),
                writeCompilationManifest = false,
            )
        )

        with(context) { build.validateNamespaces() }

        val diagnostic = context.exceptions.build().errors.single()
        assertSame(contentType, diagnostic.target?.kind)
        assertEquals("example", diagnostic.target?.localId)
        assertEquals("custom_type", diagnostic.target?.kindName)
    }
}
