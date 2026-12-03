package org.lain.engine.util.text

fun TextNode.split(delimiter: String): List<TextNode> {
    val text = StringBuilder()

    // Динамические узлы разрешаются один раз, чтобы границы частей соответствовали одному снимку текста.
    fun snapshot(node: TextNode): TextNode = when (node) {
        is Literal -> node.also { text.append(it.text) }
        is Fragment -> node.copy(children = node.children.map { snapshot(it) })
        is Dynamic -> snapshot(node.resolve())
    }

    val root = snapshot(this)
    val parts = text.toString().split(delimiter)
    if (parts.size == 1) return listOf(root)

    var start = 0
    return parts.map { part ->
        val end = start + part.length
        val result = root.sliceText(start, end)
        start = end + delimiter.length
        result
    }
}

private fun TextNode.sliceText(start: Int, end: Int): TextNode {
    var offset = 0

    fun slice(node: TextNode): TextNode? = when (node) {
        is Literal -> {
            val from = (start - offset).coerceIn(0, node.text.length)
            val to = (end - offset).coerceIn(0, node.text.length)
            offset += node.text.length
            when {
                from == to -> null
                from == 0 && to == node.text.length -> node
                else -> Literal(node.text.substring(from, to))
            }
        }
        is Fragment -> {
            val children = node.children.mapNotNull { slice(it) }
            children.takeIf { it.isNotEmpty() }?.let { node.copy(children = it) }
        }
        is Dynamic -> error("Динамический узел не разрешён перед разбиением текста")
    }

    return slice(this) ?: when (this) {
        is Literal -> Literal("")
        is Fragment -> copy(children = emptyList())
        is Dynamic -> error("Динамический узел не разрешён перед разбиением текста")
    }
}
