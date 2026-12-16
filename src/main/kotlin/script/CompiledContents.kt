package org.lain.engine.script

import org.lain.engine.script.compilation.Build

interface CompiledContents : ContentRegistry

fun <K : Identifiable, V : Any> Map<NamespaceId, ContentRegistry>.collect(contentType: ContentType<K, V>): Map<K, V> {
    val entries = mutableMapOf<K, V>()
    forEach { (_, namespace) ->
        entries.putAll(namespace[contentType])
    }
    return entries
}

fun CompiledContentsAccess.loadBuild(build: Build) {
    update(build.namespaces.with(BuiltinNamespaces.all))
}