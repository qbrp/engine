package org.lain.engine.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.script.ContentType
import org.lain.engine.script.ContentTypeId
import org.lain.engine.script.EngineId
import org.lain.engine.script.MutableContentRegistry
import org.lain.engine.script.Namespace
import org.lain.engine.script.NamespaceId

class ContentRegistryTest {
    private val type = ContentType<ChatPipelineId, String>(ContentTypeId(EngineId("core/test")), "test")
    private val emptyType = ContentType<ChatPipelineId, String>(ContentTypeId(EngineId("core/empty")), "empty")

    @Test
    fun readingMissingTypeDoesNotCreateHolder() {
        val registry = MutableContentRegistry()

        assertTrue(registry[type].isEmpty())
        assertTrue(registry.holders.isEmpty())
    }

    @Test
    fun namespaceHashDependsOnTypeAndIdsRatherThanValuesOrInsertionOrder() {
        fun namespace(entries: Map<ChatPipelineId, String>, includeEmpty: Boolean): Namespace {
            val registry = MutableContentRegistry()
            if (includeEmpty) registry.access(emptyType)
            registry.replace(type, entries)
            return Namespace(NamespaceId("test"), registry.freeze())
        }

        val first = ChatPipelineId(EngineId("test/first"))
        val second = ChatPipelineId(EngineId("test/second"))
        val left = namespace(linkedMapOf(first to "one", second to "two"), includeEmpty = true)
        val right = namespace(linkedMapOf(second to "different", first to "entries"), includeEmpty = false)
        val changed = namespace(mapOf(first to "one"), includeEmpty = false)

        assertEquals(left.contentHash, right.contentHash)
        assertNotEquals(left.contentHash, changed.contentHash)
    }
}
