package org.lain.engine.util.text

fun interface StyledCharSink {
    /** @return Продолжить обход символов последовательности символов */
    fun accept(i: Int, style: TextStyle, codePoint: Int): Boolean
}

fun interface StyledCharSequence {
    /** @return Был ли обход символов прерван */
    fun visit(sink: StyledCharSink): Boolean
}

