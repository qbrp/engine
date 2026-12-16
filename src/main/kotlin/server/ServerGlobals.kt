package org.lain.engine.server

import java.io.File

data class ServerGlobals(
    val serverId: ServerId,
    val savePath: File,
    val playerSynchronizationRadius: Int = 64,
    val playerDesynchronizationThreshold: Int = 8,
    val requireIdenticalNamespaces: Boolean = false,
    val spectateOnJoin: Boolean = false,
    val useAdventureMode: Boolean = false,
    val spectateNewbies: Boolean = false,
)
