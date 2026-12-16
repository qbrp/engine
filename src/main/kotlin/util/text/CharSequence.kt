package org.lain.engine.util.text

fun interface CharSink {
    /** @return Продолжить обход символов последовательности символов */
    fun accept(i: Int, style: TextStyle, codePoint: Int): Boolean
}

fun interface CharSequence {
    /** @return Был ли обход символов прерван */
    fun visit(sink: CharSink): Boolean
}

