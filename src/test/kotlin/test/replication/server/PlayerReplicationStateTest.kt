package org.lain.engine.test.replication.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.data.persistentId
import org.lain.engine.player.interaction.InputAction
import org.lain.engine.server.replication.PlayerReplicationState
import org.lain.engine.server.replication.ReplicationFrame
import org.lain.engine.server.replication.TrackingState
import org.lain.engine.test.support.EngineTest

class PlayerReplicationStateTest : EngineTest() {
    @Test
    fun outOnlyReplicationFrameIsNotEmpty() {
        val entity = persistentId("entity")

        assertFalse(ReplicationFrame(world = null, out = setOf(entity)).isEmpty())
    }

    @Test
    fun returningEntityIsMarkedFresh() {
        val state = TrackingState()
        val player = persistentId("player")

        state.update(setOf(player))
        state.update(emptySet())
        state.update(setOf(player))

        assertEquals(setOf(player), state.fresh)
        assertEquals(setOf(player), state.synced)
    }

    @Test
    fun entityIsRemovedOnlyWhenItStopsBeingSynced() {
        val state = TrackingState()
        val player = persistentId("player")

        state.update(setOf(player))
        state.update(emptySet())

        assertEquals(setOf(player), state.previousTickSynced - state.synced)
    }

    @Test
    fun inputTransitionsAreQueuedInTickOrderAndCopied() {
        val state = PlayerReplicationState()
        val actions = mutableSetOf<InputAction>(InputAction.Attack)

        assertTrue(state.enqueueInput(12, actions))
        actions.clear()
        assertTrue(state.enqueueInput(15, setOf(InputAction.Base)))

        assertEquals(setOf(InputAction.Attack), state.pendingInputs.pollFirstEntry().value.actions)
        assertEquals(15, state.pendingInputs.firstKey())
    }

    @Test
    fun consecutiveEqualInputsAreCoalesced() {
        val state = PlayerReplicationState()
        val attack = setOf(InputAction.Attack)

        assertTrue(state.enqueueInput(12, attack))
        assertTrue(state.enqueueInput(13, attack))
        assertTrue(state.enqueueInput(15, attack))

        assertEquals(setOf(12L), state.pendingInputs.keys)
        assertEquals(attack, state.pendingInputs.getValue(12).actions)
        assertEquals(15, state.pendingInputs.getValue(12).lastTick)
    }

    @Test
    fun duplicateOrOlderInputTickIsIgnored() {
        val state = PlayerReplicationState()

        assertTrue(state.enqueueInput(8, setOf(InputAction.Attack)))
        assertFalse(state.enqueueInput(8, setOf(InputAction.Base)))
        assertFalse(state.enqueueInput(7, setOf(InputAction.Base)))
        assertEquals(setOf(8L), state.pendingInputs.keys)
    }

    @Test
    fun newestInputIsRetainedWhenQueueIsFull() {
        val state = PlayerReplicationState()
        repeat(256) { tick ->
            val actions = if (tick % 2 == 0) setOf(InputAction.Attack) else emptySet()
            assertTrue(state.enqueueInput(tick.toLong(), actions))
        }

        assertTrue(state.enqueueInput(256, setOf(InputAction.Attack)))

        assertEquals(256, state.pendingInputs.size)
        assertFalse(state.pendingInputs.containsKey(255))
        assertEquals(setOf(InputAction.Attack), state.pendingInputs[256]?.actions)
    }
}
