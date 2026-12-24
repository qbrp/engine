package org.lain.engine.script.lua.library

import org.lain.engine.script.Module
import org.lain.engine.script.ModuleLocation
import org.lain.engine.script.ModuleManager
import org.lain.engine.script.lua.*
import org.lain.engine.script.resolveId
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.pathString
import kotlin.io.path.readText

data class LuaFileModule(
    val module: Module,
    val file: ModuleLocation,
    val document: LuaUserdata,
    val directory: LuaUserdata,
    val namespacesL: LuaTable = module.allNamespaces.toLuaTable { it.value.luaStr() },
    val allowedNamespacesL: LuaTable = module.allNamespaces.associateWith { luaValue(true) }
        .toLuaTable(
            keyTransform = { it.value.luaStr() },
            valueTransform = { it }
        ),
    val dependsL: LuaTable = module.depends.toLuaTable { it.module.value.luaStr() }
)

data class LuaModuleFile(val path: Path)

data class LuaModuleFolder(val file: Path)

context(lua: LuaScriptEngine)
fun Path.resolveModuleEntry(): LuaValue {
    return if (isDirectory()) {
        lua.moduleFolderMetaTable.newInstance(LuaModuleFolder(this))
    } else {
        lua.moduleFileMetaTable.newInstance(LuaModuleFile(this))
    }
}

context(lua: LuaScriptEngine)
fun ModuleFileUserdataType() = LuaUserdataType<LuaModuleFile> {
    functionSelf("read") { self ->
        self.path.readText().luaStr()
    }
    indexSelf { self, key ->
        when(key.tojstring()) {
            "path" -> self.path.pathString.luaStr()
            "name" -> self.path.fileName.toString().luaStr()
            "kind" -> luaValue("file")
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ModuleFolderUserdataType() = LuaUserdataType<LuaModuleFolder>() {
    functionSelf("files") { self ->
        val files = Files.list(self.file).use { paths ->
            paths.toList().associateBy { it.pathString }
        }
        files.toLuaTable(
            { it.luaStr() },
            { it.resolveModuleEntry() }
        )
    }
    indexSelf { self, key ->
        when(key.tojstring()) {
            "path" -> self.file.pathString.luaStr()
            "name" -> self.file.fileName.toString().luaStr()
            "kind" -> luaValue("folder")
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ModuleUserdataType() = LuaUserdataType<LuaFileModule> {
    functionSelfV("resolve_id") { self, args ->
        val module = self.module
        val idReference = args.arg1()
        val result = runCatching {
            when (idReference.type()) {
                LuaValue.TUSERDATA -> idReference.checkEngineId()
                LuaValue.TSTRING -> module.resolveId(idReference.tojstring())
                else -> error("Invalid id type: ${idReference.typename()} (should be string or userdata)")
            }
        }
        LuaValue.varargsOf(
            result.getOrNull()?.let { lua.idLibrary.newInstance(it) } ?: NIL,
            result.exceptionOrNull()?.message?.luaStr() ?: NIL
        )
    }
    indexSelf { self, key ->
        when (key.tojstring()) {
            "document" -> self.document
            "dir" -> self.directory
            "namespace" -> self.module.namespace.value.luaStr()
            "allowed_namespaces" -> self.allowedNamespacesL
            "namespaces" -> self.namespacesL
            "depends" -> self.dependsL
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ModulesTable(moduleManager: ModuleManager) = luaTable {
    "enabled"(
        moduleManager.modules.locationed.toList().toLuaTable { (file, module) ->
            lua.moduleUserdataType.newInstance(
                LuaFileModule(
                    module,
                    file,
                    lua.moduleFileMetaTable.newInstance(
                        LuaModuleFile(file.config)
                    ),
                    lua.moduleFolderMetaTable.newInstance(
                        LuaModuleFolder(file.directory)
                    )
                )
            )
        }
    )
    "module"(lua.moduleUserdataType.metaTable)
}
