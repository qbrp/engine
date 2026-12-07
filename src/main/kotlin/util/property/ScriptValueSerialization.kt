package org.lain.engine.util.property

import kotlin.reflect.full.starProjectedType

context(ctx: PropertyTreeBuilder)
fun ScriptValueBinding.inspectScriptValue(
    location: PropertyLocation,
): Property {
    if (this is ScriptValueBinding.Jvm) {
        return value.jvmProperty(value::class.starProjectedType, location)
    }

    val typeDescriptorId = inspectionTypeDescriptorId()
    val inspectionValue = inspectScriptInspectionValue(location)
    return ctx.property(inspectionValue, location, typeDescriptorId)
}

context(ctx: PropertyTreeBuilder)
private fun ScriptValueBinding.inspectScriptInspectionValue(
    location: PropertyLocation,
): PropertyValue {
    return when (this) {
        is ScriptValueBinding.Primitive -> PropertyValue.Scalar(value)
        is ScriptValueBinding.Table -> inspectScriptTable(location)
        is ScriptValueBinding.List -> inspectScriptList(location)
        is ScriptValueBinding.Jvm -> error("JVM entries are handled by inspectScriptValue")
        else -> error("Unsupported script inspection value class: $this")
    }
}

context(ctx: PropertyTreeBuilder)
private fun ScriptValueBinding.Table.inspectScriptTable(
    location: PropertyLocation,
): PropertyValue.Reference = reference(identity = identity) {
    PropertyCompound.Table(
        entries.map { (scriptKey, scriptValue) ->
            val propertyKey = scriptKey.prepareScriptKey()
            val keyNode = scriptKey.inspectScriptValue(location.entryKey(scriptKey, propertyKey))
            val valueLocation = location.entryValue(scriptKey, propertyKey)
            PropertyCompound.Table.Entry(
                key = keyNode,
                value = scriptValue.inspectScriptValue(valueLocation),
            )
        }
    )
}

context(ctx: PropertyTreeBuilder)
private fun ScriptValueBinding.List.inspectScriptList(
    location: PropertyLocation,
): PropertyValue.Reference = reference(identity = identity) {
    PropertyCompound.Collection(
        values.mapIndexed { index, value ->
            value.inspectScriptValue(location.index(index))
        }
    )
}

context(ctx: PropertyTreeBuilder)
private fun ScriptValueBinding.prepareScriptKey(): PropertyValue? = when (this) {
    is ScriptValueBinding.Primitive -> PropertyValue.Scalar(value)
    is ScriptValueBinding.Jvm -> prepareJvmKey(value, value::class.starProjectedType)
    is ScriptValueBinding.Table, is ScriptValueBinding.List -> ctx.reserveReference(identity)
    else -> error("Unsupported script inspection value class: $this")
}
