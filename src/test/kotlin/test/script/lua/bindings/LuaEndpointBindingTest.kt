package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.script.EngineId
import org.lain.engine.script.StaticEndpoint
import org.lain.engine.script.compilation.StaticEndpointId
import org.lain.engine.script.lua.library.EndpointUserdataType
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.luaj.vm2.LuaTable

class LuaEndpointBindingTest : LuaScriptEngineTestBase() {
    @Test
    fun serverEndpointExposesClientboundSendAlongsideItsId() = with(createLuaEngine("lua/empty.lua")) {
        val endpoint = StaticEndpoint(StaticEndpointId(EngineId("test/service")), null, null)
        val value = endpoint.toLuaUserdata()

        assertTrue(value.get("send_clientbound").isfunction())
        assertTrue(value.get("send_serverbound").isnil())
        assertEquals(endpoint.endpoint.identifier, value.get("id").tojstring())
    }

    @Test
    fun endpointBuilderRegistersCustomMethodsWithTheActualReceiver() = with(createLuaEngine("lua/empty.lua")) {
        val endpoint = StaticEndpoint(StaticEndpointId(EngineId("test/service")), null, null)
        val type = EndpointUserdataType {
            functionSelf2("send_serverbound") { self, message ->
                assertSame(endpoint.endpoint, self)
                message
            }
        }
        val value = type.newInstance(endpoint.endpoint)
        val message = LuaTable()

        assertSame(message, value.get("send_serverbound").call(value, message))
        assertEquals(endpoint.endpoint.identifier, value.get("id").tojstring())
    }
}
