package org.lain.engine.test.support

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

fun copyModuleFixture(resource: String, target: Path): Path {
    Files.createDirectories(requireNotNull(target.parent))
    requireNotNull(ModuleFixtures::class.java.getResourceAsStream("/modules/$resource")).use {
        Files.copy(it, target, REPLACE_EXISTING)
    }
    return target
}

private object ModuleFixtures
