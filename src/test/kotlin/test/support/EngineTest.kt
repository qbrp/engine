package org.lain.engine.test.support

import org.junit.jupiter.api.BeforeAll

abstract class EngineTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun beforeAll(): Unit {
            TestComponents.register()
        }
    }
}
