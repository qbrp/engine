package org.lain.engine.test.script

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.data.Nil
import org.lain.engine.data.StringVariant
import org.lain.engine.data.Variant
import org.lain.engine.script.CompiledContentsAccess
import org.lain.engine.script.CompiledNamespaces
import org.lain.engine.script.ContentType
import org.lain.engine.script.EngineId
import org.lain.engine.script.ExecutionResult
import org.lain.engine.script.MutableContentRegistry
import org.lain.engine.script.Script
import org.lain.engine.script.ScriptContext
import org.lain.engine.script.ThreadSafeCompiledContents
import org.lain.engine.script.getVoidScript
import org.lain.engine.script.toScriptId
import org.lain.engine.test.support.EngineTest

class ScriptsTest : EngineTest() {
    private val id = EngineId("test/script").toScriptId()

    @Test
    fun namedVoidScriptDiscardsTheValueAndForwardsTheContext() {
        var observed: ScriptContext? = null
        val contents = contents(object : Script<ScriptContext, Variant> {
            override fun execute(context: ScriptContext): ExecutionResult<Variant> {
                observed = context
                return ExecutionResult.Success(StringVariant("ignored"))
            }
        })
        val context = ScriptContext.ComponentMigration(Nil)
        val script = requireNotNull(contents.getVoidScript<ScriptContext.ComponentMigration>(id))

        assertEquals(ExecutionResult.Success(Unit), script.execute(context))
        assertSame(context, observed)
    }

    @Test
    fun namedVoidScriptPreservesTheFailure() {
        val failure = ExecutionResult.Failure(IllegalArgumentException("failed"))
        val contents = contents(object : Script<ScriptContext, Variant> {
            override fun execute(context: ScriptContext): ExecutionResult<Variant> = failure
        })
        val script = requireNotNull(contents.getVoidScript<ScriptContext.ComponentMigration>(id))

        assertSame(failure, script.execute(ScriptContext.ComponentMigration(Nil)))
    }

    private fun contents(script: Script<ScriptContext, Variant>): CompiledContentsAccess {
        val registry = MutableContentRegistry()
        registry.replace(ContentType.SCRIPTS, mapOf(id to script))
        return ThreadSafeCompiledContents(CompiledNamespaces(registry = registry.freeze()))
    }
}
