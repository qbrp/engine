package org.lain.engine.client.mc

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.shapes.CollisionContext
import org.lain.cyberia.ecs.exists
import org.lain.cyberia.ecs.hasComponent
import org.lain.cyberia.ecs.removeComponent
import org.lain.cyberia.ecs.setComponent
import org.lain.engine.client.EngineClient
import org.lain.engine.client.script.startInspection
import org.lain.engine.mc.literalText
import org.lain.engine.mc.voxelPos
import org.lain.engine.player.handItem
import org.lain.engine.player.username
import org.lain.engine.script.lua.LuaFunctionChunk
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.library.luaWorld
import org.lain.engine.data.PersistentIdComponent
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.world.LightBehaviour
import org.lain.engine.world.LightSource
import org.lain.engine.world.Luminance
import org.luaj.vm2.LuaError
import org.lain.engine.util.text.parseTextNode
import org.lain.engine.util.math.MutableEVec3

fun registerClientEngineCommands(engineClient: EngineClient) {
    ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
        dispatcher.register(
            ClientCommandManager.literal("spatialcaption")
                .then(ClientCommandManager.argument("text", StringArgumentType.greedyString())
                    .executes { ctx ->
                        val session = engineClient.gameSession ?: return@executes 0
                        val hit = ctx.source.client.blockHitResult
                        if (hit == null || hit.type != net.minecraft.world.phys.HitResult.Type.BLOCK) {
                            ctx.source.sendError(literalText("Посмотрите на блок."))
                            return@executes 0
                        }
                        val block = hit.blockPos
                        session.spatialCaptions.addText(
                            MutableEVec3(block.x + 0.5f, block.y + 1f, block.z + 0.5f),
                            StringArgumentType.getString(ctx, "text").parseTextNode()
                        )
                        1
                    })
        )
        dispatcher.register(
            ClientCommandManager.literal("edclient")
                .then(
                    ClientCommandManager.literal("illuminate")
                        .executes { ctx ->
                            val gameSession = engineClient.gameSession ?: return@executes 0
                            with(gameSession.world) {
                                val entity = gameSession.mainPlayer.entity
                                if (entity.hasComponent<LightSource>()) {
                                    entity.removeComponent<LightSource>()
                                    entity.removeComponent<Luminance>()
                                } else {
                                    entity.setComponent(LightSource(LightBehaviour.Cone()))
                                    entity.setComponent(Luminance(14))
                                }
                            }
                            1
                        }
                )
        )
        dispatcher.register(
            ClientCommandManager.literal("scriptexecclient")
                .then(
                    ClientCommandManager.argument("statement", StringArgumentType.greedyString())
                        .executes { ctx ->
                            val gameSession = engineClient.gameSession ?: return@executes 0
                            try {
                                with(gameSession.luaContext) {
                                    val function = LuaFunctionChunk(
                                        StringArgumentType.getString(ctx, "statement"),
                                        "player", "world"
                                    )

                                    ctx.source.sendFeedback(
                                        literalText(
                                            function.execute(
                                                this,
                                                gameSession.mainPlayer.coerceToLua(), //playerId
                                                gameSession.world.luaWorld() //world
                                            )
                                                .tojstring()
                                        )
                                    )
                                }
                            } catch (e: LuaError) {
                                ctx.source.sendError(literalText(e.message ?: "error"))
                            }
                            1
                        }
                )
        )
        dispatcher.register(
            ClientCommandManager.literal("blockhint")
                .then(
                    ClientCommandManager.literal("add")
                        .then(
                            ClientCommandManager.argument("text", StringArgumentType.greedyString())
                                .executes { ctx ->
                                    val gameSession = engineClient.gameSession ?: return@executes 0
                                    val text = StringArgumentType.getString(ctx, "text")
                                    val player = ctx.source.player ?: return@executes 0
                                    val world = ctx.source.world ?: return@executes 0

                                    val start = player.eyePosition
                                    val end = start.add(player.getViewVector(0f).scale(8.0))
                                    val results = world.clip(
                                        ClipContext(
                                            start,
                                            end,
                                            ClipContext.Block.COLLIDER,
                                            ClipContext.Fluid.NONE,
                                            CollisionContext.empty()
                                        )
                                    )

                                    if (world.getBlockState(results.blockPos).isAir) {
                                        ctx.source.sendError(literalText("Вы не смотрите на блок!"))
                                        return@executes 0
                                    }

                                    gameSession.handler.onBlockHintAdd(results.blockPos.voxelPos(), text)
                                    ctx.source.sendFeedback(literalText("Добавлено описание: $text"))
                                    1
                                }
                        )
                )
                .then(
                    ClientCommandManager.literal("remove")
                        .then(
                            ClientCommandManager.argument("index", IntegerArgumentType.integer())
                                .executes { ctx ->
                                    val gameSession = engineClient.gameSession ?: return@executes 0
                                    val index = IntegerArgumentType.getInteger(ctx, "index")
                                    val hitResult = ctx.source.client.blockHitResult ?: return@executes 0
                                    val world = ctx.source.world ?: return@executes 0


                                    val voxelPos = hitResult.blockPos.voxelPos()
                                    val hint = gameSession.world.chunkStorage.getBlockHint(voxelPos)

                                    if (world.getBlockState(hitResult.blockPos).isAir) {
                                        ctx.source.sendError(literalText("Вы не смотрите на блок!"))
                                        return@executes 0
                                    } else if (hint == null) {
                                        ctx.source.sendError(literalText("У блока нет описания!"))
                                        return@executes 0
                                    } else if (hint.texts.size - 1 < index) {
                                        val size = hint.texts.size - 1
                                        val builder = StringBuilder("У блока нет описания под индексом $index! ")
                                        if (size == 0) {
                                            builder.append("Доступен только индекс 0.")
                                        } else {
                                            builder.append("Доступен диапазон: 0-$size.")
                                        }
                                        ctx.source.sendError(literalText(builder.toString()))
                                        return@executes 0
                                    } else if (index < 0) {
                                        ctx.source.sendError(literalText("Индекс не может быть меньше 0!"))
                                        return@executes 0
                                    }

                                    val text = hint.texts[index]

                                    gameSession.handler.onBlockHintRemove(voxelPos, index)
                                    ctx.source.sendFeedback(literalText("Удалено описание под индексом $index: $text"))
                                    1
                                }
                        )
                )
        )

        dispatcher.register(
            ClientCommandManager.literal("inspector")
                .then(
                    ClientCommandManager.literal("block")
                        .executes { ctx ->
                            val gameSession = engineClient.gameSession ?: return@executes 0
                            val world = ctx.source.world ?: return@executes 0
                            val hitResult = ctx.source.client.blockHitResult ?: return@executes 0

                            val blockPos = hitResult.blockPos
                            val voxel = gameSession.world.chunkStorage.getDynamicVoxel(blockPos.voxelPos())
                            if (world.getBlockState(blockPos).isAir) {
                                ctx.source.sendError(literalText("Вы не смотрите на блок!"))
                                return@executes 0
                            } else if (voxel == null) {
                                ctx.source.sendError(literalText("Блок не является сущностью!"))
                                return@executes 0
                            }

                            gameSession.startInspection(voxel)
                            1
                        }
                )
                .then(
                    ClientCommandManager.literal("item")
                        .executes { ctx ->
                            val gameSession = engineClient.gameSession ?: return@executes 0
                            val item = gameSession.mainPlayer.handItem ?: run {
                                ctx.source.sendError(literalText("Вы не держите предмет!"))
                                return@executes 0
                            }
                            gameSession.startInspection(item)
                            1
                        }
                )
                .then(
                    ClientCommandManager.literal("self")
                        .executes { ctx ->
                            val gameSession = engineClient.gameSession ?: return@executes 0
                            gameSession.startInspection(gameSession.mainPlayer.entity)
                            1
                        }
                )
                .then(
                    ClientCommandManager.literal("player")
                        .then(
                            ClientCommandManager.argument("nickname", StringArgumentType.word())
                                .suggests { _, builder ->
                                    engineClient.gameSession?.playerStorage?.all
                                        ?.map { it.username }
                                        ?.filter { it.startsWith(builder.remaining, ignoreCase = true) }
                                        ?.forEach { builder.suggest(it) }
                                    builder.buildFuture()
                                }
                                .executes { ctx ->
                                    val gameSession = engineClient.gameSession ?: return@executes 0
                                    val nickname = StringArgumentType.getString(ctx, "nickname")
                                    val player = gameSession.playerStorage.all
                                        .firstOrNull { it.username.equals(nickname, ignoreCase = true) }
                                        ?: run {
                                            ctx.source.sendError(literalText("Игрок $nickname не найден на клиенте!"))
                                            return@executes 0
                                        }
                                    gameSession.startInspection(player.entity)
                                    1
                                }
                        )
                )
                .then(
                    ClientCommandManager.literal("entity")
                        .then(
                            ClientCommandManager.argument("id", IntegerArgumentType.integer(0))
                                .executes { ctx ->
                                    val gameSession = engineClient.gameSession ?: return@executes 0
                                    val componentManager = gameSession.world.componentManager
                                    val entity = componentManager.entityId(IntegerArgumentType.getInteger(ctx, "id"))

                                    with(gameSession.world) {
                                        if (!entity.exists()) {
                                            ctx.source.sendError(literalText("Сущность под идентификатором $entity не существует!"))
                                        } else if (!entity.hasComponent<PersistentIdComponent>()) {
                                            ctx.source.sendError(literalText("Сущность не существует на стороне сервера!"))
                                        } else {
                                            gameSession.startInspection(entity)
                                        }
                                    }
                                    1
                                }
                        )
                )
        )
    }
}
