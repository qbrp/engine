package org.lain.engine.mc.server

import kotlinx.coroutines.CancellationException
import net.minecraft.server.level.ServerPlayer
import org.lain.engine.Constants
import org.lain.engine.mc.commands.FriendlyException
import org.lain.engine.mc.commands.friendlyError
import org.lain.engine.mc.getPlayer
import org.lain.engine.mc.hasPermission
import org.lain.engine.mc.isOp
import org.lain.engine.mc.players
import org.lain.engine.mc.sendMessage
import org.lain.engine.player.PlayerId
import org.lain.engine.player.PlayerLoadSettings
import org.lain.engine.player.Username
import org.lain.engine.player.character.CHARACTER_PROVIDING_PERMISSION
import org.lain.engine.script.NamespaceHashMapValidationResult
import org.lain.engine.script.validateNamespaceHashMap
import org.lain.engine.server.Notification
import org.lain.engine.transport.network.ConnectionAuthorization
import org.lain.engine.transport.network.ConnectionSession
import org.lain.engine.transport.network.ServerConnectionManager
import org.lain.engine.transport.packet.GeneralServerData
import org.lain.engine.transport.packet.LOGIN_REQUEST
import org.lain.engine.transport.packet.JoinGamePacket
import org.lain.engine.transport.packet.ServerHelloPacket
import org.lain.engine.transport.packet.LoginRequestPacket
import org.lain.engine.transport.request.RequestRejectedException

class ServerAuthorizationHandler(
    private val connectionManager: ServerConnectionManager,
    private val server: DedicatedEngineMinecraftServer,
) {
    fun run() {
        server.engine.requests.register(CLIENT_HELLO_REQUEST) { context, packet ->
            val entity = server.minecraftServer.getPlayer(context.sender)
                ?: error("Игрок не найден")
            authRequest { onAuth(packet, entity, context.sender) }
        }
        server.engine.requests.register(LOGIN_REQUEST) { context, packet ->
            val connection = connectionManager.getSession(context.sender)
            val authorization = connection.authorization
                ?: error("Авторизация не начата")
            check(!authorization.started) { "Авторизация уже выполняется" }
            authorization.started = true
            try {
                authRequest { finishAuthorization(connection, authorization.verificationData, authorization.mods, packet) }
            } finally {
                if (connection.authorization === authorization) connection.authorization = null
            }
        }
    }

    fun onDisconnect(connection: ConnectionSession) {
        connection.authorization = null
    }

    private suspend fun <T> authRequest(block: suspend () -> T): T = try {
        block()
    } catch (e: FriendlyException) {
        throw RequestRejectedException("AUTHORIZATION_FAILED", e.message.orEmpty())
    }

    fun stop() {
        connectionManager.iterateSessions().forEach { onDisconnect(it) }
    }

    private fun onAuth(packet: ClientHelloPacket, entity: ServerPlayer, id: PlayerId): ServerHelloPacket {
        val connection = connectionManager.getSession(id)
        if (connection.authorization != null) {
            friendlyError("Авторизация игрока уже выполняется")
        }
        if (server.engine.playerStorage.get(id) != null) {
            friendlyError("Игрок уже авторизован")
        }

        if (packet.version !in Constants.ALLOWED_VERSIONS) {
            val versionsText = if (Constants.ALLOWED_VERSIONS.size == 1) {
                Constants.ALLOWED_VERSIONS.first()
            } else {
                "одна из следующих: ${Constants.ALLOWED_VERSIONS.map { "<newline>$it" }}"
            }
            friendlyError("Несовместимая версия. Установлена ${packet.version}, в то время как требуется $versionsText")
        }

        val engine = server.engine
        val mods = packet.mods
        val minimapPermission = entity.isOp || entity.hasPermission("minimap")
        val hasMinimap =
            mods.contains("xaeroworldmap") || mods.contains("xaerominimap") || mods.contains("voxelmap") || mods.contains(
                "journeymap"
            )
        if (!minimapPermission && hasMinimap) {
            friendlyError(
                "<bold>Вы были исключены с сервера из-за мода на мини-карту</bold><newline>$MINIMAP_WARNING"
            )
        }

        val verificationData = GeneralServerData(
            engine.globals.serverId,
            engine.globals.requireIdenticalNamespaces,
            entity.hasPermission(CHARACTER_PROVIDING_PERMISSION),
            engine.namespacedStorage.get().namespaceHashMap,
        )
        connection.authorization = ConnectionAuthorization(verificationData, mods.toSet())
        return ServerHelloPacket(verificationData)
    }

    private suspend fun finishAuthorization(
        connection: ConnectionSession,
        verificationData: GeneralServerData,
        mods: Set<String>,
        response: LoginRequestPacket,
    ): JoinGamePacket {
        val engine = server.engine
        requireCurrentSession(connection)
        val entity = server.minecraftServer.getPlayer(connection.playerId)
            ?: throw CancellationException("Игрок покинул сервер во время авторизации")

        if (verificationData.requireIdenticalNamespaces) {
            val validationResult = validateNamespaceHashMap(
                response.namespaces,
                verificationData.namespaceHashMap,
            )
            if (validationResult is NamespaceHashMapValidationResult.Error) {
                friendlyError(validationResult.computeErrorMessage())
            }
        }

        val notifications = mutableListOf<Notification>()
        if (mods.contains("freecam")) {
            notifyOperators("Freecam", connection.username)
            notifications += Notification.FREECAM
        }

        val settings = EngineMinecraftServer.serverMinecraftPlayerLoadSettings(
            engine,
            entity,
            connection.playerId,
            response.developerModeStatus,
            notifications,
            verificationData.canProvideCharacters
        )

        val player = engine.playerLoader.loadPreparing(
            settings = settings,
            account = PlayerLoadSettings.Account(response.character),
            beforeCommit = { requireCurrentSession(connection) },
            onCreated = { connection.player = it },
        )
        requireCurrentSession(connection)
        return engine.handler.createJoinGamePacket(player, notifications)
    }

    private fun requireCurrentSession(connection: ConnectionSession) {
        val currentSession = connectionManager.getSessionOrNull(connection.playerId)
        if (!connection.isOpen || currentSession !== connection) {
            throw CancellationException("Сессия игрока изменилась во время авторизации")
        }
    }

    internal fun notifyOperators(id: String, username: Username) {
        server.minecraftServer.players
            .filter { it.isOp }
            .forEach { it.sendMessage("<red>[!]<reset><gold> $username зашел на сервер с $id</gold>") }
    }

    companion object {
        val MINIMAP_WARNING = "Использование мини-карт запрещено."
    }
}
