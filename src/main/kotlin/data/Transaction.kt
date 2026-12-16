package org.lain.engine.data

import org.lain.engine.util.ecs.EntityCommandBuffer
import org.lain.engine.world.World

import kotlinx.coroutines.CompletableDeferred
import org.lain.cyberia.ecs.destroy
import org.lain.engine.script.CallbackType
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.ScriptContext
import org.lain.engine.server.EngineServer
import org.lain.cyberia.ecs.EntityId
import kotlin.collections.plusAssign

enum class TransactionState {
    ACTIVE,
    CLOSING,
    COMMITTING,
    COMMIT_FAILED,
    COMMITTED,
    MERGED,
    ROLLED_BACK,
}

internal class TransactionTree {
    val lock = Any()
}

class PendingEntityLoad internal constructor(
    val reservation: EntityLoadReservation,
) {
    var migrations: List<PlannedMigration>? = null
        private set
    var entity: EntityId? = null
        private set
    var persistentData: EntityPersistenceData? = null
        private set

    fun bind(entity: EntityId, persistenceData: EntityPersistenceData?) {
        check(this.entity == null)
        this.entity = entity
        this.persistentData = persistenceData
    }

    fun planMigration(migrations: List<PlannedMigration>) {
        check(this.migrations == null)
        this.migrations = migrations.toList()
    }
}

class TransactionContext internal constructor(
    val world: World,
    private val server: EngineServer,
    private val parent: TransactionContext? = null,
    private val tree: TransactionTree = TransactionTree(),
) {
    val coordinator = server.entityCoordinator
    val commands = EntityCommandBuffer(world)

    private val children = mutableSetOf<TransactionContext>()
    private val entityLoads = mutableListOf<PendingEntityLoad>()
    private val entityLeases = mutableListOf<EntityLease>()
    private val afterCommitHooks = mutableListOf<() -> Unit>()
    private val afterRollbackHooks = mutableListOf<() -> Unit>()

    private var _state = TransactionState.ACTIVE

    val state: TransactionState
        get() = synchronized(tree.lock) {
            _state
        }

    private var childrenFinished = CompletableDeferred<Unit>().apply {
        complete(Unit)
    }

    fun adoptEntityLoad(
        reservation: EntityLoadReservation,
    ): PendingEntityLoad {
        try {
            return synchronized(tree.lock) {
                checkActive()

                PendingEntityLoad(reservation).also {
                    entityLoads += it
                }
            }
        } catch (e: Throwable) {
            try {
                coordinator.abortLoadReservation(reservation, e)
            } catch (abortFailure: Throwable) {
                e.addCleanupFailure(abortFailure)
            }
            throw e
        }
    }

    fun registerEntityLease(lease: EntityLease) {
        try {
            synchronized(tree.lock) {
                checkActive()
                entityLeases += lease
            }
        } catch (cause: Throwable) {
            try {
                coordinator.releaseEntity(lease)
            } catch (releaseFailure: Throwable) {
                cause.addCleanupFailure(releaseFailure)
            }
            throw cause
        }
    }

    fun afterCommit(hook: () -> Unit) {
        synchronized(tree.lock) {
            checkActive()
            afterCommitHooks += hook
        }
    }

    fun afterRollback(hook: () -> Unit) {
        synchronized(tree.lock) {
            checkActive()
            afterRollbackHooks += hook
        }
    }

    fun child(): TransactionContext = synchronized(tree.lock) {
        checkActive()

        if (children.isEmpty()) {
            childrenFinished = CompletableDeferred()
        }

        TransactionContext(world, server, this, tree)
            .also { children += it }
    }

    suspend fun awaitChildren() {
        val signal = synchronized(tree.lock) {
            when (_state) {
                TransactionState.ACTIVE -> {
                    _state = TransactionState.CLOSING
                }
                else -> error(
                    "Cannot await children while transaction is $_state"
                )
            }

            childrenFinished
        }

        signal.await()
    }

    fun commit() {
        val loads = mutableListOf<Pair<PendingEntityLoad, EntityId>>()
        val leases = mutableListOf<EntityLease>()

        synchronized(tree.lock) {
            check(
                _state == TransactionState.ACTIVE ||
                        _state == TransactionState.CLOSING
            ) {
                "Cannot commit transaction while transaction is $_state"
            }

            check(children.isEmpty()) {
                "Cannot commit transaction with active children"
            }

            if (parent != null) {
                check(
                    parent._state == TransactionState.ACTIVE ||
                            parent._state == TransactionState.CLOSING
                ) {
                    "Cannot merge transaction into parent while parent is ${parent._state}"
                }

                parent.commands.merge(commands)
                parent.entityLoads.addAll(entityLoads)
                parent.entityLeases.addAll(entityLeases)
                parent.afterCommitHooks.addAll(afterCommitHooks)
                parent.afterRollbackHooks.addAll(afterRollbackHooks)
                afterCommitHooks.clear()
                afterRollbackHooks.clear()
                parent.removeChildLocked(this)

                _state = TransactionState.MERGED
                return
            }

            check(server.isOnThread()) {
                "Root transaction must be committed on the server thread"
            }

            loads += entityLoads.map { load ->
                val entity = checkNotNull(load.entity) {
                    "Cannot commit transaction with unfinished entity load " +
                            load.reservation.uuid
                }
                load to entity
            }
            leases += entityLeases

            _state = TransactionState.COMMITTING
        }

        try {
            loads.forEach { (load, _) ->
                load.migrations?.forEach(PlannedMigration::migrate)
            }
        } catch (cause: Throwable) {
            rollbackSafely(cause, allowCommitting = true)
            throw cause
        }

        var publishedLoadCount = 0
        try {
            commands.applyRetainingCreatedEntities()

            loads.forEach { (load, entity) ->
                val result = world.simulation.callbacks.of(CallbackType.ENTITY_MATERIALIZATION)?.execute(
                    ScriptContext.EntityMaterialization(
                        entity,
                        world,
                        load.reservation.uuid,
                        load.persistentData
                    )
                )
                if (result is ExecutionResult.Failure) throw result.error
            }

            loads.forEach { (load, entity) ->
                coordinator.completeLoadReservation(load.reservation, entity)
                publishedLoadCount++
            }
        } catch (cause: Throwable) {
            val rollbackHooks = failCommit()
            commands.clear()

            try {
                val unfinishedLoads = loads.drop(publishedLoadCount).map { it.first }
                abortLoads(unfinishedLoads, cause)
                destroyEntities(
                    commands.takeCreatedEntities() + unfinishedLoads.mapNotNull { it.entity },
                    cause,
                )
                releaseLeases(leases, cause)
            } finally {
                runRollbackHooks(rollbackHooks, cause)
            }
            throw cause
        }

        commands.commitCreatedEntities()

        val releaseFailure = releaseLeases(leases)
        if (releaseFailure != null) {
            val rollbackHooks = failCommit()
            runRollbackHooks(rollbackHooks, releaseFailure)
            throw releaseFailure
        }

        runCommitHooks(completeCommit())
    }

    fun rollback(cause: Throwable) = rollback(cause, allowCommitting = false)

    fun rollbackIfActive(cause: Throwable) = rollbackSafely(
        cause,
        allowCommitting = false,
        ignoreInactive = true,
    )

    private fun rollbackSafely(
        cause: Throwable,
        allowCommitting: Boolean,
        ignoreInactive: Boolean = false,
    ) {
        try {
            rollback(cause, allowCommitting, ignoreInactive)
        } catch (rollbackFailure: Throwable) {
            cause.addCleanupFailure(rollbackFailure)
        }
    }

    private fun rollback(
        cause: Throwable,
        allowCommitting: Boolean,
        ignoreInactive: Boolean = false,
    ) {
        val leases = mutableListOf<EntityLease>()
        val loads = mutableListOf<PendingEntityLoad>()
        val createdEntities = mutableSetOf<EntityId>()
        val rollbackHooks = mutableListOf<() -> Unit>()

        synchronized(tree.lock) {
            if (ignoreInactive && _state != TransactionState.ACTIVE && _state != TransactionState.CLOSING) {
                return
            }

            check(_state != TransactionState.MERGED) {
                "Merged transaction cannot be rolled back independently"
            }

            if (_state == TransactionState.ROLLED_BACK) {
                return
            }

            check(
                _state == TransactionState.ACTIVE ||
                        _state == TransactionState.CLOSING ||
                        (allowCommitting && _state == TransactionState.COMMITTING)
            ) {
                "Cannot rollback transaction while transaction is $_state"
            }

            check(children.isEmpty()) {
                "Cannot rollback transaction with active children"
            }

            commands.clear()
            createdEntities += commands.takeCreatedEntities()
            parent?.removeChildLocked(this)
            leases += entityLeases
            loads += entityLoads
            rollbackHooks += takeRollbackHooksLocked()

            _state = TransactionState.ROLLED_BACK
        }

        try {
            abortLoads(loads, cause)
            destroyEntities(createdEntities + loads.mapNotNull { it.entity }, cause)
            releaseLeases(leases, cause)
        } finally {
            runRollbackHooks(rollbackHooks, cause)
        }
    }

    private fun completeCommit(): List<() -> Unit> = synchronized(tree.lock) {
        check(_state == TransactionState.COMMITTING) {
            "Transaction state changed while committing: $_state"
        }

        _state = TransactionState.COMMITTED
        afterRollbackHooks.clear()
        afterCommitHooks.toList().also {
            afterCommitHooks.clear()
        }
    }

    private fun failCommit(): List<() -> Unit> = synchronized(tree.lock) {
        check(_state == TransactionState.COMMITTING) {
            "Transaction state changed while committing: $_state"
        }

        _state = TransactionState.COMMIT_FAILED
        takeRollbackHooksLocked()
    }

    private fun takeRollbackHooksLocked(): List<() -> Unit> {
        check(Thread.holdsLock(tree.lock))
        afterCommitHooks.clear()
        return afterRollbackHooks.asReversed().toList().also {
            afterRollbackHooks.clear()
        }
    }

    private fun runCommitHooks(hooks: Iterable<() -> Unit>) {
        var failure: Throwable? = null
        hooks.forEach { hook ->
            try {
                hook()
            } catch (hookFailure: Throwable) {
                failure = failure?.also {
                    it.addCleanupFailure(hookFailure)
                } ?: hookFailure
            }
        }
        failure?.let { throw it }
    }

    private fun runRollbackHooks(hooks: Iterable<() -> Unit>, cause: Throwable) {
        hooks.forEach { hook ->
            try {
                hook()
            } catch (hookFailure: Throwable) {
                cause.addCleanupFailure(hookFailure)
            }
        }
    }

    private fun abortLoads(loads: Iterable<PendingEntityLoad>, failure: Throwable) {
        loads.forEach { load ->
            try {
                coordinator.abortLoadReservation(load.reservation, failure)
            } catch (abortFailure: Throwable) {
                failure.addCleanupFailure(abortFailure)
            }
        }
    }

    private fun destroyEntities(entities: Iterable<EntityId>, failure: Throwable) {
        val snapshot = entities.toSet()
        try {
            server.execute {
                snapshot.forEach { entity ->
                    try {
                        if (world.componentManager.exists(entity)) {
                            with(world) { entity.destroy() }
                        }
                    } catch (destroyFailure: Throwable) {
                        failure.addCleanupFailure(destroyFailure)
                    }
                }
            }
        } catch (scheduleFailure: Throwable) {
            failure.addCleanupFailure(scheduleFailure)
        }
    }

    private fun releaseLeases(
        leases: Iterable<EntityLease>,
        initialFailure: Throwable? = null,
    ): Throwable? {
        var failure = initialFailure
        leases.forEach { lease ->
            try {
                coordinator.releaseEntity(lease)
            } catch (releaseFailure: Throwable) {
                failure = failure?.also {
                    it.addCleanupFailure(releaseFailure)
                } ?: releaseFailure
            }
        }
        return failure
    }

    private fun removeChildLocked(child: TransactionContext) {
        check(Thread.holdsLock(tree.lock))

        children -= child

        if (children.isEmpty()) {
            childrenFinished.complete(Unit)
        }
    }

    private fun checkActive() {
        check(_state == TransactionState.ACTIVE) {
            "Cannot perform this action while transaction is $_state"
        }
    }

    private fun Throwable.addCleanupFailure(failure: Throwable) {
        if (failure !== this) {
            addSuppressed(failure)
        }
    }
}

fun EngineServer.createTransactionContext(world: World) = TransactionContext(world, this)

suspend inline fun <T> TransactionContext.withChild(
    block: suspend (childContext: TransactionContext) -> T
): T {
    val child = child()
    return child.rollbackOnFailure(block)
}

suspend inline fun <T> TransactionContext.rollbackOnFailure(
    block: suspend (context: TransactionContext) -> T
): T {
    return try {
        block(this).also {
            this.commit()
        }
    } catch (e: Throwable) {
        rollbackIfActive(e)
        throw e
    }
}
