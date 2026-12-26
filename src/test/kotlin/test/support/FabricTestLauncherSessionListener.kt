package org.lain.engine.test.support

import net.fabricmc.loader.impl.launch.FabricLauncherBase
import org.junit.platform.launcher.LauncherSession
import org.junit.platform.launcher.LauncherSessionListener

class FabricTestLauncherSessionListener : LauncherSessionListener {
    override fun launcherSessionOpened(session: LauncherSession) {
        val thread = Thread.currentThread()
        val previousLoader = thread.contextClassLoader
        val fabricLoader = FabricLauncherBase.getLauncher().targetClassLoader
        try {
            // Инициализируем Mixin с загрузчиком Fabric до того, как Gradle начнёт загружать тесты.
            // Иначе ServiceLoader плагинов может смешать классы Fabric и загрузчика Gradle.
            thread.contextClassLoader = fabricLoader
            fabricLoader.loadClass("org.lain.engine.test.support.EngineTest")
        } finally {
            thread.contextClassLoader = previousLoader
        }
    }
}
