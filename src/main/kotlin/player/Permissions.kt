package org.lain.engine.player

fun EnginePlayer.hasPermission(permission: String): Boolean {
    if (world.isClient) return true
    return world.server?.hasPermission(this, permission) == true
}
