package org.lain.engine.test.support

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.lain.engine.test.support.disconnectTestDatabase
import org.lain.engine.server.EngineServer
import org.lain.engine.transport.ServerTransportContext
import org.lain.engine.util.Injector

suspend fun EngineServer.pumpUntil(condition: () -> Boolean) = withTimeout(5_000) {
    while (!condition()) {
        update()
        delay(1)
    }
    update()
}

fun EngineServer.closeTestServer(previousTransport: ServerTransportContext? = null): Unit = runBlocking {
    var failure: Throwable? = null
    suspend fun finish(block: suspend () -> Unit) {
        try {
            block()
        } catch (cause: Throwable) {
            if (failure == null) failure = cause else if (failure !== cause) failure.addSuppressed(cause)
        }
    }

    // Завершения фоновых задач ещё могут требовать выполнения очереди владельца ECS.
    finish {
        characterManager.close()
        val job = characterManager.coroutineScope.coroutineContext[Job]!!
        pumpUntil { job.children.none() }
    }
    finish { playerPersistence.close() }
    finish { chunkPersistence.close() }
    finish { update() }
    finish { stop() }
    finish { disconnectTestDatabase(database) }
    finish {
        previousTransport?.let { Injector.register<ServerTransportContext>(it) }
            ?: Injector.unregister<ServerTransportContext>()
    }
    failure?.let { throw it }
}
