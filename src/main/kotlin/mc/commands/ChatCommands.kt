package org.lain.engine.mc.commands

import com.mojang.brigadier.arguments.StringArgumentType
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.EntityArgument
import org.lain.engine.chat.MessageSource
import org.lain.engine.chat.messageSource
import org.lain.engine.mc.displayNameMiniMessage
import org.lain.engine.player.developerMode
import org.lain.engine.player.username
import org.lain.engine.util.requireEngineMinecraftServerLazy

fun ServerCommandDispatcher.registerServerCustomChatCommands() {
    val server by requireEngineMinecraftServerLazy()
    val engine by lazy { server.engine }

    register(
        Commands.literal("pm")
            .then(
                Commands.argument("player", EntityArgument.player())
                    .then(
                        Commands.argument("text", StringArgumentType.greedyString())
                            .executeCatching { ctx ->
                                val text = ctx.command.getString("text")
                                val recipient = ctx.command.getPlayer("player")
                                val authorPlayer = ctx.requirePlayer()

                                if (recipient == authorPlayer && !authorPlayer.developerMode) {
                                    ctx.sendError("Вы не можете написать самому себе")
                                    return@executeCatching
                                }

                                val channel = engine.chat.settings.pmChannel
                                engine.chat.sendMessage(
                                    recipient.messageSource(channel),
                                    text,
                                    MessageSource.getPlayer(authorPlayer, channel),
                                    channel,
                                    placeholders = mapOf(
                                        "pm_receiver_username" to recipient.username,
                                        "pm_receiver_name" to recipient.displayNameMiniMessage,
                                    )
                                )
                            }
                    )
            )
    )
}