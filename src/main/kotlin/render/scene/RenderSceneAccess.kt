package org.lain.engine.render.scene

import org.lain.engine.util.ecs.ComponentWorldAccess

/** Доступ к ECS сцены без зависимости от клиентского рендеринга */
interface RenderSceneAccess : ComponentWorldAccess

fun ComponentWorldAccess.renderSceneOrNull(): RenderSceneAccess? = this as? RenderSceneAccess
