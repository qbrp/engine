package org.lain.engine.test.script.content

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.ContentType
import org.lain.engine.script.ContentTypeId
import org.lain.engine.script.EngineId
import org.lain.engine.script.FrozenContentRegistry
import org.lain.engine.script.MutableContentRegistry
import org.lain.engine.script.Namespace
import org.lain.engine.script.NamespaceId
import org.lain.engine.script.ThreadSafeCompiledContents

class ContentRegistryTest {
    private val type = ContentType<ChatPipelineId, String>(ContentTypeId(EngineId("core/test")), "test")
    private val otherType = ContentType<ChatPipelineId, String>(ContentTypeId(EngineId("core/other")), "test")
    private val draftType = type.copy(id = ContentTypeId(EngineId("core/draft")), ephemeral = true)
    private val first = ChatPipelineId(EngineId("test/first"))
    private val second = ChatPipelineId(EngineId("test/second"))

    @Test
    fun readingMissingTypeDoesNotCreateHolder() {
        val registry = MutableContentRegistry()

        assertTrue(registry[type].isEmpty())
        assertTrue(registry.holders.isEmpty())
    }

    @Test
    fun accessReusesTheHolderAndMutableReadsObserveChanges() {
        val registry = MutableContentRegistry()
        val entries = registry.access(type)
        val view = registry[type]
        entries[first] = "one"

        assertSame(entries, registry.access(type.copy()))
        assertEquals(mapOf(first to "one"), view)
        assertEquals(type, registry.holders.single().type)
    }

    @Test
    fun typesWithTheSameAliasAndEntryIdsHaveIndependentHolders() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        registry.access(otherType)[first] = "other"

        assertEquals(mapOf(first to "one"), registry[type])
        assertEquals(mapOf(first to "other"), registry[otherType])
        assertEquals(setOf(type, otherType), registry.holders.map { it.type }.toSet())
    }

    @Test
    fun replacementRemovesOldEntriesAndPreservesOtherTypes() {
        val registry = MutableContentRegistry()
        val entries = registry.access(type)
        entries[first] = "old"
        registry.access(otherType)[first] = "other"

        registry.replace(type, mapOf(second to "new"))

        assertSame(entries, registry.access(type))
        assertEquals(mapOf(second to "new"), entries)
        assertEquals(mapOf(first to "other"), registry[otherType])
    }

    @Test
    fun replacingWithTheRegistrysOwnEntriesPreservesThem() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"

        registry.replace(type, registry[type])

        assertEquals(mapOf(first to "one"), registry[type])
    }

    @Test
    fun replacementCopiesTheSourceMap() {
        val registry = MutableContentRegistry()
        val source = mutableMapOf(first to "one")
        registry.replace(type, source)

        source.clear()

        assertEquals(mapOf(first to "one"), registry[type])
    }

    @Test
    fun emptyReplacementClearsOnlyItsType() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        registry.access(otherType)[first] = "other"

        registry.replace(type, emptyMap())

        assertTrue(registry[type].isEmpty())
        assertEquals(mapOf(first to "other"), registry[otherType])
    }

    @Test
    fun clearingEphemeralTypesPreservesFinalContent() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        registry.access(draftType)[first] = "draft"

        registry.clearEphemeralTypes()
        registry.clearEphemeralTypes()

        assertEquals(mapOf(first to "one"), registry[type])
        assertTrue(registry[draftType].isEmpty())
        assertEquals(listOf(type), registry.holders.map { it.type })
    }

    @Test
    fun freezingRemovesEphemeralHoldersFromTheBuilderAndResult() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        registry.access(draftType)[first] = "draft"

        val frozen = registry.freeze()

        assertEquals(mapOf(first to "one"), frozen[type])
        assertTrue(frozen[draftType].isEmpty())
        assertEquals(listOf(type), frozen.holders.map { it.type })
        assertEquals(listOf(type), registry.holders.map { it.type })
    }

    @Test
    fun frozenContentDoesNotFollowBuilderMutations() {
        val registry = MutableContentRegistry()
        val entries = registry.access(type)
        entries[first] = "one"
        val frozen = registry.freeze()

        entries[first] = "changed"
        entries[second] = "two"
        registry.replace(type, emptyMap())
        registry.access(otherType)[first] = "other"

        assertEquals(mapOf(first to "one"), frozen[type])
        assertTrue(frozen[otherType].isEmpty())
        assertEquals(listOf(type), frozen.holders.map { it.type })
    }

    @Test
    fun frozenEntriesAndHolderCollectionCannotBeMutated() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        val frozen = registry.freeze()

        assertThrows<UnsupportedOperationException> { (frozen[type] as MutableMap<*, *>).clear() }
        assertThrows<UnsupportedOperationException> { frozen.holders.single().entries.clear() }
        assertThrows<UnsupportedOperationException> { (frozen.holders as MutableCollection<*>).clear() }
        assertEquals(mapOf(first to "one"), frozen[type])
    }

    @Test
    fun repeatedFreezesCaptureIndependentVersions() {
        val registry = MutableContentRegistry()
        registry.access(type)[first] = "one"
        val initial = registry.freeze()
        registry.access(type)[first] = "two"
        val updated = registry.freeze()

        assertEquals(mapOf(first to "one"), initial[type])
        assertEquals(mapOf(first to "two"), updated[type])
    }

    @Test
    fun namespacedRegistryMergesTypesAndEntries() {
        val left = namespace("left", mapOf(first to "one"))
        val rightRegistry = MutableContentRegistry().apply {
            replace(type, mapOf(second to "two"))
            replace(otherType, mapOf(first to "other"))
        }
        val right = Namespace(NamespaceId("right"), rightRegistry.freeze())

        val merged = FrozenContentRegistry.namespaced(linkedMapOf(left.id to left, right.id to right))

        assertEquals(mapOf(first to "one", second to "two"), merged[type])
        assertEquals(mapOf(first to "other"), merged[otherType])
        assertEquals(mapOf(first to "one"), left[type])
        assertEquals(mapOf(second to "two"), right[type])
    }

    @Test
    fun laterNamespaceReplacesAnEntryWithTheSameTypeAndId() {
        val left = namespace("left", mapOf(first to "one"))
        val right = namespace("right", mapOf(first to "two"))

        val merged = FrozenContentRegistry.namespaced(linkedMapOf(left.id to left, right.id to right))

        assertEquals(mapOf(first to "two"), merged[type])
        assertEquals(mapOf(first to "one"), left[type])
    }

    @Test
    fun emptyNamespacesProduceAnEmptyRegistryWithoutCreatingHoldersOnRead() {
        for (registry in listOf(FrozenContentRegistry.EMPTY, FrozenContentRegistry.namespaced(emptyMap()))) {
            assertTrue(registry[type].isEmpty())
            assertTrue(registry.holders.isEmpty())
        }
    }

    @Test
    fun namespaceHashIgnoresValuesInsertionOrderAndEmptyHolders() {
        val left = namespace("test", linkedMapOf(first to "one", second to "two"), includeEmpty = true)
        val right = namespace("test", linkedMapOf(second to "different", first to "entries"))

        assertEquals(left.contentHash, right.contentHash)
    }

    @Test
    fun namespaceHashChangesWithEntryIdsOrContentTypeIds() {
        val original = namespace("test", mapOf(first to "one"))
        val changed = namespace("test", mapOf(second to "one"))
        val otherRegistry = MutableContentRegistry().apply { replace(otherType, mapOf(first to "one")) }
        val other = Namespace(NamespaceId("test"), otherRegistry.freeze())

        assertNotEquals(original.contentHash, other.contentHash)
        assertNotEquals(original.contentHash, changed.contentHash)
    }

    @Test
    fun frozenNamespaceHashAndEntriesRemainConsistentAfterBuilderChanges() {
        val registry = MutableContentRegistry().apply { replace(type, mapOf(first to "one")) }
        val original = Namespace(NamespaceId("test"), registry.freeze())
        val hash = original.contentHash

        registry.replace(type, mapOf(second to "two"))

        assertEquals(hash, original.contentHash)
        assertEquals(mapOf(first to "one"), original[type])
        val changed = Namespace(original.id, registry.freeze())
        assertNotEquals(original.contentHash, changed.contentHash)
    }

    @Test
    fun updatingCompiledContentsReplacesEntriesAndNamespaceHashesTogether() {
        val original = namespace("test", mapOf(first to "one"))
        val changed = namespace("test", mapOf(second to "two"))
        val contents = ThreadSafeCompiledContents(CompiledNamespaces(mapOf(original.id to original)))

        contents.update(CompiledNamespaces(mapOf(changed.id to changed)))

        assertEquals(mapOf(second to "two"), contents[type])
        assertEquals(mapOf(changed.id to changed.contentHash), contents.get().namespaceHashMap)
    }

    private fun namespace(
        name: String,
        entries: Map<ChatPipelineId, String>,
        includeEmpty: Boolean = false,
    ): Namespace {
        val registry = MutableContentRegistry()
        if (includeEmpty) registry.access(otherType)
        registry.replace(type, entries)
        return Namespace(NamespaceId(name), registry.freeze())
    }
}
