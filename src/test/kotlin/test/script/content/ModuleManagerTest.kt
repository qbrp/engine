package org.lain.engine.test.script.content

import com.google.common.jimfs.Configuration
import com.google.common.jimfs.Jimfs
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.script.Module
import org.lain.engine.script.ModuleDependency
import org.lain.engine.script.ModuleLocation
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.ModuleNamespaceOverlapException
import org.lain.engine.script.NamespaceId
import org.lain.engine.test.support.copyModuleFixture
import java.nio.file.FileSystem
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

class ModuleManagerTest {
    private lateinit var filesystem: FileSystem
    private lateinit var root: Path
    private val alpha = NamespaceId("alpha")
    private val beta = NamespaceId("beta")

    @BeforeEach
    fun setup() {
        filesystem = Jimfs.newFileSystem(Configuration.unix())
        root = Files.createDirectory(filesystem.getPath("/modules"))
    }

    @AfterEach
    fun teardown() {
        filesystem.close()
    }

    @Test
    fun discoversRootAndNestedModuleFilesAndPreservesTheirLocations() {
        val first = fixture("alpha.yaml", "module.yaml")
        val second = fixture("beta.yaml", "group/nested/module.yaml")
        fixture("invalid.yaml", "group/ignored.yaml")
        Files.createDirectories(root.resolve("not-a-file/module.yaml"))
        val manager = ModuleManager()

        val result = manager.composeModules(root, setOf(alpha, beta))

        assertSame(result, manager.modules)
        assertEquals(mapOf(ModuleLocation(first) to Module(alpha), ModuleLocation(second) to Module(beta)), result.locationed)
        assertEquals(second.parent, result.locationed.keys.single { it.config == second }.directory)
    }

    @Test
    fun readsModuleMetadataAndIgnoresUnknownFields() {
        val config = fixture("metadata.yaml", "alpha/module.yaml")

        val module = ModuleManager().composeModules(root, setOf(alpha)).locationed.getValue(ModuleLocation(config))

        assertEquals(Module(alpha, listOf(NamespaceId("shared")), listOf(ModuleDependency(beta)), mapOf("tools" to beta)), module)
    }

    @Test
    fun selectsModulesByPrimaryNamespace() {
        fixture("shared-alpha.yaml", "alpha/module.yaml")
        fixture("beta.yaml", "beta/module.yaml")
        val manager = ModuleManager()

        assertEquals(listOf(beta), manager.composeModules(root, setOf(beta)).locationed.values.map { it.namespace })
        assertTrue(manager.composeModules(root, setOf(NamespaceId("shared"))).locationed.isEmpty())
        assertTrue(manager.composeModules(root, emptySet()).locationed.isEmpty())
        assertTrue(manager.composeModules(root, setOf(NamespaceId("missing"))).locationed.isEmpty())
    }

    @Test
    fun disabledModuleDoesNotCauseNamespaceOverlap() {
        fixture("shared-alpha.yaml", "alpha/module.yaml")
        fixture("shared-beta.yaml", "beta/module.yaml")

        assertEquals(listOf(alpha), ModuleManager().composeModules(root, setOf(alpha)).locationed.values.map { it.namespace })
    }

    @Test
    fun overlappingEnabledModulesReportTheNamespaceAndBothLocations() {
        val first = fixture("shared-alpha.yaml", "alpha/module.yaml")
        val second = fixture("shared-beta.yaml", "beta/module.yaml")

        val failure = assertThrows<ModuleNamespaceOverlapException> {
            ModuleManager().composeModules(root, setOf(alpha, beta))
        }

        assertTrue(failure.message.orEmpty().contains("shared"))
        assertTrue(failure.message.orEmpty().contains(first.toString()))
        assertTrue(failure.message.orEmpty().contains(second.toString()))
    }

    @Test
    fun duplicatePrimaryNamespacesAreRejected() {
        fixture("alpha.yaml", "one/module.yaml")
        fixture("alpha.yaml", "two/module.yaml")

        assertThrows<ModuleNamespaceOverlapException> { ModuleManager().composeModules(root, setOf(alpha)) }
    }

    @Test
    fun repeatedNamespaceWithinOneModuleIsNotAnOverlapBetweenModules() {
        fixture("repeated-namespaces.yaml", "alpha/module.yaml")

        val module = ModuleManager().composeModules(root, setOf(alpha)).locationed.values.single()

        assertEquals(listOf(NamespaceId("shared"), alpha), module.allNamespaces)
    }

    @Test
    fun recompositionReplacesPreviouslyLoadedModules() {
        val first = fixture("alpha.yaml", "alpha/module.yaml")
        val manager = ModuleManager()
        val original = manager.composeModules(root, setOf(alpha))
        Files.delete(first)
        fixture("beta.yaml", "beta/module.yaml")

        val replacement = manager.composeModules(root, setOf(alpha, beta))

        assertEquals(listOf(alpha), original.locationed.values.map { it.namespace })
        assertEquals(listOf(beta), replacement.locationed.values.map { it.namespace })
        assertSame(replacement, manager.modules)
    }

    @Test
    fun validationFailurePreservesPreviouslyLoadedModules() {
        fixture("shared-alpha.yaml", "alpha/module.yaml")
        val manager = ModuleManager()
        val original = manager.composeModules(root, setOf(alpha))
        fixture("shared-beta.yaml", "beta/module.yaml")

        assertThrows<ModuleNamespaceOverlapException> { manager.composeModules(root, setOf(alpha, beta)) }

        assertSame(original, manager.modules)
    }

    @Test
    fun malformedYamlPreservesPreviousStateAndCanBeRetriedAfterRepair() {
        val config = fixture("alpha.yaml", "alpha/module.yaml")
        val manager = ModuleManager()
        val original = manager.composeModules(root, setOf(alpha))
        copyModuleFixture("invalid.yaml", config)

        assertThrows<SerializationException> { manager.composeModules(root, setOf(alpha)) }
        assertSame(original, manager.modules)

        copyModuleFixture("beta.yaml", config)
        assertEquals(listOf(beta), manager.composeModules(root, setOf(beta)).locationed.values.map { it.namespace })
    }

    @Test
    fun reservedCoreNamespaceIsRejected() {
        fixture("core.yaml", "core/module.yaml")

        assertThrows<IllegalArgumentException> { ModuleManager().composeModules(root, setOf(NamespaceId("core"))) }
    }

    @Test
    fun emptyDirectoryProducesAnEmptyResult() {
        assertTrue(ModuleManager().composeModules(root, setOf(alpha)).locationed.isEmpty())
    }

    @Test
    fun missingDirectoryReportsAnIoFailureAndPreservesState() {
        val manager = ModuleManager()
        val original = manager.modules

        assertThrows<NoSuchFileException> { manager.composeModules(root.resolve("missing"), setOf(alpha)) }

        assertSame(original, manager.modules)
    }

    @Test
    fun discoverySupportsUnixAndWindowsFileSystems() {
        for (configuration in listOf(Configuration.unix(), Configuration.windows())) {
            Jimfs.newFileSystem(configuration).use { filesystem ->
                val root = Files.createDirectory(filesystem.rootDirectories.first().resolve("modules"))
                val config = copyModuleFixture("alpha.yaml", root.resolve("nested").resolve("module.yaml"))

                val result = ModuleManager().composeModules(root, setOf(alpha))

                assertEquals(Module(alpha), result.locationed.getValue(ModuleLocation(config)))
            }
        }
    }

    private fun fixture(name: String, relativePath: String): Path = copyModuleFixture(name, root.resolve(relativePath))
}
