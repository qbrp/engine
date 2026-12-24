package org.lain.engine.client.script

import icyllis.modernui.mc.MuiModApi
import org.lain.cyberia.ecs.EntityId
import org.lain.engine.client.GameSession
import org.lain.engine.client.render.ui.EntityInspectorFragment
import org.lain.engine.data.PersistentId
import org.lain.engine.data.persistentId
import org.lain.engine.script.EntityInspectionSnapshotDto
import org.lain.engine.util.getEntityDebugNameId
import org.lain.engine.util.property.PropertyEdit
import org.lain.engine.util.property.PropertyPathDto

class EntityInspection(
    private val gameSession: GameSession,
    val entity: EntityId,
    val persistentId: PersistentId
) {
    private var aborted: Boolean = false
    private var stopped: Boolean = false
    @Volatile var data: EntityInspectionSnapshotDto? = null
        private set
    @Volatile var rate: Int = 5
        private set
    lateinit var fragment: EntityInspectorFragment

    fun abort(reason: String) {
        fragment.abort(reason)
        aborted = true
        gameSession.entityInspections.remove(persistentId)
    }

    fun updateData(data: EntityInspectionSnapshotDto) {
        if (aborted) return
        this.data = data
        fragment.onDataUpdated(data)
    }

    fun updateRate(rate: Int) {
        if (aborted) return
        this.rate = rate
        gameSession.handler.onEntityInspection(persistentId, rate)
    }

    fun editValue(componentType: String, path: PropertyPathDto, editOperation: PropertyEdit, snapshotId: String? = null) {
        if (aborted) return
        val snapshot = data ?: return
        gameSession.handler.onEntityInspectionEdit(persistentId, snapshotId ?: snapshot.snapshotId, componentType, path, editOperation)
    }

    fun markDirty(componentType: String) {
        if (aborted) return
        gameSession.handler.onEntityInspectionMarkDirty(persistentId, componentType)
    }

    fun stop() {
        if (stopped) return
        stopped = true
        aborted = true
        val current = gameSession.entityInspections[persistentId]
        if (current != null && current !== this) return
        gameSession.handler.onEntityInspectionStop(persistentId)
        gameSession.entityInspections.remove(persistentId)
    }
}

fun GameSession.startInspection(entityId: EntityId): Unit = with(world) {
    val persistentId = entityId.persistentId()
    EntityInspection(this@startInspection, entityId, persistentId).also {
        it.fragment = EntityInspectorFragment(it, entityId.getEntityDebugNameId().name, namespacedStorage)
        entityInspections[persistentId] = it
        handler.onEntityInspection(persistentId, it.rate)
        MuiModApi.openScreen(it.fragment)
    }
}
