package org.lain.engine.client.render.ui.property

import imgui.ImGui
import imgui.flag.ImGuiTableColumnFlags
import imgui.flag.ImGuiTreeNodeFlags
import imgui.type.ImBoolean
import imgui.type.ImDouble
import imgui.type.ImFloat
import imgui.type.ImInt
import imgui.type.ImString
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.DictionaryVariant
import org.lain.engine.data.IdVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.NumVariant
import org.lain.engine.data.ScalarVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.TaggedVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.script.EngineId
import org.lain.engine.util.Color
import org.lain.engine.util.property.Property
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyEdit
import org.lain.engine.util.property.PropertyPathDto
import org.lain.engine.util.property.PropertyReference
import org.lain.engine.util.property.PropertyTree
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyTypeDescriptorId
import org.lain.engine.util.property.PropertyValue
import org.lain.engine.util.property.ClassKind

data class PendingEdit(
    val original: PropertyValue?,
    val edited: PropertyValue,
    val sendImmediately: Boolean = true
)

class PropertyEditor(
    val id: String,
    root: Property,
    tree: PropertyTree,
    val shortDoubleFormatting: ImBoolean = ImBoolean(true),
    val showTypes: ImBoolean = ImBoolean(true),
    expandAll: Boolean = false,
    val editValue: (Property, PropertyEdit) -> Unit,
) {
    private val open = mutableSetOf<PropertyPathDto>()
    private val pendingRecursiveExpansions = mutableSetOf<PropertyPathDto>()
    private val propertyEdits = mutableMapOf<PropertyPathDto, PendingEdit>()
    var root: Property = root
        private set
    var tree: PropertyTree = tree
        private set
    var expandAll = expandAll
        set(value) {
            if (!value) open.clear()
            field = value
        }

    private var lastRefIndex = tree.compounds.keys.minByOrNull { it.value }?.value ?: 0

    fun addCompound(compound: PropertyCompound, type: PropertyTypeDescriptorId): PropertyReference {
        val compounds = tree.compounds.toMutableMap()

        require(tree.types.contains(type)) { error("Unknown type $type") }

        val key = PropertyReference(++lastRefIndex)
        compounds[key] = compound

        tree = tree.copy(compounds = compounds)
        return key
    }

    fun addProperty(value: PropertyValue?, path: PropertyPathDto, type: PropertyTypeDescriptorId): Property {
        val properties = tree.properties.toMutableMap()
        require(tree.types.contains(type)) { error("Unknown type $type") }
        return Property(value, path, type)
            .also {
                properties[path] = it
                tree = tree.copy(properties = properties)
            }
    }

    fun update(root: Property, tree: PropertyTree) {
        open.removeIf { it !in tree.properties.keys }
        pendingRecursiveExpansions.removeIf { it !in tree.properties.keys }
        propertyEdits.entries.removeIf { (path, edit) ->
            val currentValue = tree.properties[path]?.value
            // насчет последнего спорно - быть может пользователь все равно хочет применить изменения?
            // особенно спорно в композитных типах
            path !in tree.properties || currentValue == edit.edited || currentValue != edit.original
        }
        this.root = root
        this.tree = tree
    }

    fun renderRoot(label: String, afterLabel: () -> Unit = {}) {
        renderRow(label, root, emptySet(), false, afterLabel)
    }

    fun resolveType(id: PropertyTypeDescriptorId) = tree.types[id] ?: PropertyTypeDescriptor.Unknown

    private fun renderRow(
        label: String,
        property: Property,
        ancestors: Set<PropertyReference>,
        expandDescendants: Boolean,
        afterLabel: () -> Unit = {},
    ) {
        val reference = property.value as? PropertyValue.Reference
        val compound = reference?.let { tree.compounds[it.objectId] }
        val cyclic = reference != null && reference.objectId in ancestors
        val expandable = compound != null && !cyclic

        ImGui.tableNextRow()
        ImGui.tableNextColumn()

        if (expandable) {
            if (expandAll || expandDescendants || property.path in pendingRecursiveExpansions) {
                open += property.path
            }
            ImGui.setNextItemOpen(property.path in open)
        }

        val flags = if (expandable) 0 else ImGuiTreeNodeFlags.Leaf or ImGuiTreeNodeFlags.NoTreePushOnOpen
        val opened = ImGui.treeNodeEx(nodeId(property.path), flags, label.replace("%", "%%"))
        if (expandable) updateNodeState(property.path, opened)

        afterLabel()

        ImGui.tableNextColumn()

        val descriptor = resolveType(property.type)
        val valueDescriptor = descriptor.resolveValueType(property.value.variantOrNull())

        if (showTypes.get()) {
            val displayDescriptor = if (descriptor == PropertyTypeDescriptor.Unknown) valueDescriptor else descriptor
            val typeName = displayDescriptor.formatString()
            ImGui.textDisabled(typeName)
            val fullTypeName = displayDescriptor.formatString(fullName = true)
            if (typeName != fullTypeName && ImGui.isItemHovered()) {
                ImGui.beginTooltip()
                ImGui.textUnformatted(fullTypeName)
                ImGui.endTooltip()
            }
            ImGui.tableNextColumn()
        }

        val value = property.value
        var focus = false

        if (value == null && propertyEdits[property.path] == null) {
            if (ImGui.selectable("null##$id-${property.path}")) {
                val emptyValue = valueDescriptor.emptyValue(property.type, property.path)
                if (emptyValue != null) {
                    propertyEdits[property.path] = PendingEdit(null, emptyValue, false)
                    focus = true
                }
            }
        }

        val pendingEdit = propertyEdits[property.path]

        if (ImGui.beginTable("##${property.path}-layout", 2)) {
            ImGui.tableSetupColumn("Input", ImGuiTableColumnFlags.WidthStretch)
            ImGui.tableSetupColumn("Button", ImGuiTableColumnFlags.WidthFixed)

            ImGui.tableNextColumn()
            ImGui.setNextItemWidth(-1f)
            if (focus) ImGui.setKeyboardFocusHere()
            when (val value = value ?: pendingEdit?.edited) {
                is PropertyValue.Scalar -> {
                    value.value.render(property, valueDescriptor, pendingEdit, focus)
                }
                is PropertyValue.Tagged -> {
                    value.value.render(property, valueDescriptor, pendingEdit, focus)
                }
                is PropertyValue.Reference -> when {
                    cyclic -> ImGui.textDisabled("Циклическая ссылка")
                    compound == null -> ImGui.textColored(Color.RED.integer, "Данные отсутствуют")
                    compound.isEmpty -> ImGui.textDisabled("empty")
                    !opened -> ImGui.textUnformatted(compound.formatString(ancestors + value.objectId) ?: "")
                }
                else -> {}
            }

            ImGui.tableNextColumn()
            if (descriptor is PropertyTypeDescriptor.Nullable && value != null) {
                ImGui.sameLine()
                if (ImGui.smallButton("null")) {
                    propertyEdits.remove(property.path)
                    editValue(property, PropertyEdit.Set(Nil))
                }
            }

            ImGui.endTable()
        }

        if (expandable && opened) {
            val expandChildren = pendingRecursiveExpansions.remove(property.path) || expandAll || expandDescendants
            compound.render(ancestors + reference.objectId, expandChildren)
            ImGui.treePop()
        }
    }

    private fun PropertyCompound.render(
        ancestors: Set<PropertyReference>,
        expandDescendants: Boolean
    ) {
        when (this) {
            is PropertyCompound.Collection -> {
                values.forEachIndexed { index, value ->
                    renderRow(index.toString(), value, ancestors, expandDescendants)
                }
            }

            is PropertyCompound.Record -> {
                fields.forEach { (key, entry) ->
                    renderRow(key, entry, ancestors, expandDescendants)
                }
            }

            is PropertyCompound.Table -> {
                entries.forEach { (key, value) ->
                    renderRow(key.formatString(ancestors), value, ancestors, expandDescendants)
                }
            }
        }
    }

    private fun Variant.render(
        node: Property,
        descriptor: PropertyTypeDescriptor,
        edit: PendingEdit?,
        focused: Boolean,
    ) {
        val currentValue = edit?.edited.variantOrNull() ?: this

        fun submit(changed: Boolean, value: Variant) {
            val deactivated = ImGui.isItemDeactivatedAfterEdit()
            if (changed || (edit?.sendImmediately == false && deactivated)) {
                tryEditValue(value, node, edit?.sendImmediately != false || deactivated)
            }
        }

        if (descriptor is PropertyTypeDescriptor.Enum) {
            val currentName = currentValue.textOrNull()
            if (currentName == null) {
                ImGui.textUnformatted(currentValue.formatString(descriptor))
                return
            }
            val selectedIndex = ImInt(descriptor.values.indexOf(currentName))
            val changed = editableProperty(node, focused) {
                ImGui.combo(it, selectedIndex, descriptor.values.toTypedArray())
            }
            if (changed) descriptor.values.getOrNull(selectedIndex.get())?.let {
                tryEditValue(StringVariant(it), node, send = true)
            }
            return
        }

        val kind = (descriptor as? PropertyTypeDescriptor.Scalar)?.kind
        val number = currentValue.numberOrNull()
        val text = currentValue.textOrNull()
        val decoded = currentValue.decoded()
        val boolean = currentValue.untagged() as? BoolVariant
        when {
            kind == ClassKind.BOOL && boolean != null -> {
                val input = ImBoolean(boolean.value)
                val changed = editableProperty(node, focused, null) { ImGui.checkbox(it, input) }
                if (changed) tryEditValue(BoolVariant(input.get()), node, send = true)
            }
            kind == ClassKind.DOUBLE && number != null -> {
                val input = ImDouble(number.toDouble())
                val changed = editableProperty(node, focused) { ImGui.inputDouble(it, input) }
                submit(changed, NumVariant(input.get()))
            }
            kind == ClassKind.FLOAT && number != null -> {
                val input = ImFloat(number.toFloat())
                val changed = editableProperty(node, focused) { ImGui.inputFloat(it, input) }
                submit(changed, NumVariant(input.get().toDouble()))
            }
            kind == ClassKind.INT && number != null -> {
                val input = ImInt(number.toInt())
                val changed = editableProperty(node, focused) { ImGui.inputInt(it, input) }
                submit(changed, IntVariant(input.get()))
            }
            kind == ClassKind.COLOR && decoded is Color -> {
                val channels = decoded.getRGBComponents()
                val changed = editableProperty(node, focused) { ImGui.colorEdit4(it, channels) }
                val colorVariant = Color(channels[0], channels[1], channels[2], channels[3]).encodeToTaggedVariant()
                submit(changed, colorVariant)
            }
            text != null && (kind == ClassKind.STRING || kind == ClassKind.CHAR || kind == ClassKind.ID) -> {
                val input = ImString(text, maxOf(256, text.toByteArray().size + 64))
                val changed = editableProperty(node, focused) { ImGui.inputText(it, input) }
                val value = input.get()
                when (kind) {
                    ClassKind.ID -> runCatching { EngineId(value) }.getOrNull()?.let {
                        submit(changed, IdVariant(it.full))
                    }
                    ClassKind.CHAR -> if (value.length == 1) submit(changed, StringVariant(value))
                    else -> submit(changed, StringVariant(value))
                }
            }
            else -> {
                ImGui.textUnformatted(currentValue.formatString(descriptor))
                if (kind == ClassKind.ENTITY_REF && ImGui.isItemHovered()) {
                    val fields = (currentValue.untagged() as? DictionaryVariant)?.entries
                    if (fields != null) {
                        ImGui.beginTooltip()
                        fields.forEach { (key, value) ->
                            ImGui.textUnformatted("${key.textOrNull() ?: key.formatString()}: ${value.formatString()}")
                        }
                        ImGui.endTooltip()
                    }
                }
            }
        }
    }

    private fun tryEditValue(
        value: Variant,
        node: Property,
        send: Boolean,
    ) {
        val path = node.path
        val propertyValue = when(value) {
            is ScalarVariant -> PropertyValue.Scalar(value)
            is TaggedVariant -> PropertyValue.Tagged(value)
            else -> TODO()
        }
        val lastEdit = propertyEdits[path] ?: PendingEdit(node.value, propertyValue)
        propertyEdits[path] = lastEdit.copy(edited = propertyValue, sendImmediately = send)
        if (send) editValue(node, PropertyEdit.Set(value))
    }

    private fun editableProperty(
        node: Property,
        focused: Boolean,
        width: Float? = -1f,
        input: (labelId: String) -> Boolean
    ): Boolean {
        width?.let { ImGui.setNextItemWidth(it) }
        val changed = input(editableId(node))
        // Потеря активности виджета отменяет только неотправленный черновик.
        if (propertyEdits[node.path]?.sendImmediately == false && !ImGui.isItemActive() && !changed && !focused && !ImGui.isItemDeactivatedAfterEdit()
        ) {
            propertyEdits.remove(node.path)
        }
        return changed
    }

    private fun editableId(node: Property) = "##input-${node.path}"

    private fun updateNodeState(nodePath: PropertyPathDto, isOpen: Boolean) {
        val recursiveClick = ImGui.getIO().keyShift && ImGui.isItemClicked()
        val toggled = ImGui.isItemToggledOpen()
        if (!toggled && !recursiveClick) return

        val targetOpen = if (toggled) isOpen else !isOpen
        if (targetOpen) {
            open += nodePath
            if (recursiveClick) {
                pendingRecursiveExpansions += nodePath
            }
        } else {
            open -= nodePath
            pendingRecursiveExpansions -= nodePath
            propertyEdits.keys.removeAll { it == nodePath || it.isDescendantOf(nodePath) }
            if (recursiveClick) {
                open.removeAll { path ->
                    path.isDescendantOf(nodePath)
                }
                pendingRecursiveExpansions.removeAll { path ->
                    path.isDescendantOf(nodePath)
                }
            }
        }
    }

    private fun nodeId(nodePath: PropertyPathDto): String {
        return "inspection-tree-$id-$nodePath"
    }
}
