package org.lain.engine.script

data class ContentChangeSet(
    val append: FrozenContentRegistry,
    val remove: FrozenContentRegistry
)

fun CompiledContentsAccess.apply(changes: ContentChangeSet) {

}