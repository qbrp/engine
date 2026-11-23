package org.lain.engine.client.resources

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.decodeFromStream
import java.io.File
import java.io.FileInputStream
import java.io.Reader

@JvmInline
value class SourceFile(val file: File) {
    fun toPath() = file.toPath()

    inline fun <reified T : Any> yaml(): T {
        return Yaml.default.decodeFromStream<T>(file.inputStream())
    }

    fun openInputStream(): FileInputStream = file.inputStream()

    fun <R> read(use: (Reader) -> R) = openInputStream().use {
        it.reader().use(use)
    }

    fun resolve(child: String) = nullable(file.resolve(child))

    companion object {
        fun nullable(file: File): SourceFile? {
            return if (!file.exists()) {
                null
            } else {
                SourceFile(file)
            }
        }
    }
}

fun File.toSourceFile() = SourceFile(this)

fun SourceFile?.getOrThrow() = this ?: error("Файл не найден")