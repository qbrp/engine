package org.lain.engine.test.script.lua.bindings

import com.google.common.jimfs.Configuration
import com.google.common.jimfs.Jimfs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.script.NamespaceId
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.test.support.copyModuleFixture
import java.nio.file.Files

class LuaModuleBindingTest : LuaScriptEngineTestBase() {
    @Test
    fun discoveredModuleExposesMetadataAndReadsItsDocumentFromMemory() {
        Jimfs.newFileSystem(Configuration.unix()).use { filesystem ->
            val root = filesystem.getPath("/modules")
            val config = copyModuleFixture("metadata.yaml", root.resolve("alpha/module.yaml"))
            val lua = createLuaEngine("lua/empty.lua")
            val modules = lua.dependencies.moduleManager.composeModules(root, setOf(NamespaceId("alpha")))

            lua.updateModules(modules)

            val enabled = lua.engineTable["modules"]["enabled"].checktable()
            assertEquals(1, enabled.length())
            val module = enabled[1]
            assertEquals("alpha", module["namespace"].checkjstring())
            assertEquals(listOf("shared", "alpha"), module["namespaces"].checktable().let { table ->
                (1..table.length()).map { table[it].checkjstring() }
            })
            assertTrue(module["allowed_namespaces"]["shared"].checkboolean())
            assertEquals("beta", module["depends"][1].checkjstring())
            val document = module["document"]
            assertEquals("file", document["kind"].checkjstring())
            assertEquals("module.yaml", document["name"].checkjstring())
            assertEquals(config.toString(), document["path"].checkjstring())
            val expected = requireNotNull(javaClass.getResourceAsStream("/modules/metadata.yaml"))
                .bufferedReader().use { it.readText() }
            assertEquals(expected, document["read"].call(document).checkjstring())
        }
    }

    @Test
    fun moduleDirectoryListsCurrentFilesAndNestedFoldersOnTheSameFileSystem() {
        Jimfs.newFileSystem(Configuration.unix()).use { filesystem ->
            val root = filesystem.getPath("/modules")
            val config = copyModuleFixture("alpha.yaml", root.resolve("alpha/module.yaml"))
            val nestedConfig = copyModuleFixture("beta.yaml", config.parent.resolve("nested/module.yaml"))
            val lua = createLuaEngine("lua/empty.lua")
            val modules = lua.dependencies.moduleManager.composeModules(root, setOf(NamespaceId("alpha")))
            lua.updateModules(modules)
            val directory = lua.engineTable["modules"]["enabled"][1]["dir"]

            val entries = directory["files"].call(directory).checktable()

            assertEquals("folder", directory["kind"].checkjstring())
            assertEquals("alpha", directory["name"].checkjstring())
            assertEquals(config.parent.toString(), directory["path"].checkjstring())
            assertEquals(setOf(config.toString(), nestedConfig.parent.toString()), entries.keys().map { it.checkjstring() }.toSet())
            assertEquals("file", entries[config.toString()]["kind"].checkjstring())
            val nested = entries[nestedConfig.parent.toString()]
            assertEquals("folder", nested["kind"].checkjstring())
            val nestedEntries = nested["files"].call(nested).checktable()
            assertEquals("module.yaml", nestedEntries[nestedConfig.toString()]["name"].checkjstring())

            Files.delete(nestedConfig)
            assertEquals(0, nested["files"].call(nested).checktable().keys().size)
        }
    }
}
