package org.lain.engine.test

import org.junit.jupiter.api.Test
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString

class TextTest {
    @Test
    fun textVisitsAllLiterals() {
        val node = Fragment(
            children = listOf(
                Fragment(
                    children = listOf(
                        Literal("Небесный параплан, пенопластовая боль. "),
                        Literal("Прощенье на губах, очнись герой. ")
                    )
                ),
                Literal("Растаял лёд, в руках занозы, эй чудак, ну вытри слёзы. ")
            )
        )
        val text =
            "Небесный параплан, пенопластовая боль. Прощенье на губах, очнись герой. Растаял лёд, в руках занозы, эй чудак, ну вытри слёзы. "
        assert(node.asString() == text)
    }
}