package org.lain.engine.test.client.ui

import imgui.ImGui
import imgui.flag.ImGuiKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.client.render.ui.property.PropertyEditor
import org.lain.engine.data.BoolVariant
import org.lain.engine.data.Nil
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.encodeToTaggedVariant
import org.lain.engine.util.Color
import org.lain.engine.util.property.ClassKind
import org.lain.engine.util.property.Property
import org.lain.engine.util.property.PropertyCompound
import org.lain.engine.util.property.PropertyEdit
import org.lain.engine.util.property.PropertyPathDto
import org.lain.engine.util.property.PropertyReference
import org.lain.engine.util.property.PropertyTree
import org.lain.engine.util.property.PropertyTypeDescriptor
import org.lain.engine.util.property.PropertyTypeDescriptorId
import org.lain.engine.util.property.PropertyValue

class PropertyEditorRenderingTest {
    @Test
    fun expandedTreeUsesOneTableRowPerProperty() {
        val rootRef = PropertyReference(1)
        val childRef = PropertyReference(2)
        val recordType = PropertyTypeDescriptorId(1)
        val boolType = PropertyTypeDescriptorId(2)
        val rootPath = PropertyPathDto(emptyList())
        val childPath = rootPath.withSegment(PropertyPathDto.Segment.Field("child"))
        val flagPath = childPath.withSegment(PropertyPathDto.Segment.Field("enabled"))
        val parentPath = childPath.withSegment(PropertyPathDto.Segment.Field("parent"))
        val missingPath = rootPath.withSegment(PropertyPathDto.Segment.Field("optional"))
        val root = Property(PropertyValue.Reference(rootRef), rootPath, recordType)
        val child = Property(PropertyValue.Reference(childRef), childPath, recordType)
        val flag = Property(PropertyValue.Scalar(BoolVariant(true)), flagPath, boolType)
        val parent = Property(PropertyValue.Reference(rootRef), parentPath, recordType)
        val missing = Property(null, missingPath, boolType)
        val tree = PropertyTree(
            listOf(root, child, flag, parent, missing).associateBy { it.path },
            mapOf(
                rootRef to PropertyCompound.Record(mapOf("child %s %s" to child, "optional" to missing)),
                childRef to PropertyCompound.Record(mapOf("enabled" to flag, "parent" to parent)),
            ),
            mapOf(
                recordType to PropertyTypeDescriptor.Record("test.Node", emptyList()),
                boolType to PropertyTypeDescriptor.Scalar(ClassKind.BOOL),
            ),
        )
        val editor = PropertyEditor("test", root, tree) { _, _ -> }
        withImGui {
            editor.expandAll = true
            renderFrame(editor, expectedLastRow = 4)
            editor.expandAll = false
            renderFrame(editor, expectedLastRow = 0)

            val replacementRoot = Property(PropertyValue.Scalar(BoolVariant(false)), rootPath, boolType)
            editor.update(replacementRoot, PropertyTree(mapOf(rootPath to replacementRoot), emptyMap(), tree.types))
            renderFrame(editor, expectedLastRow = 0)
        }
    }

    @Test
    fun editingBooleanInTableSendsUpdatedValue() {
        assertBooleanEdit(PropertyTypeDescriptor.Scalar(ClassKind.BOOL))
    }

    @Test
    fun unknownBooleanTypeUsesCheckbox() {
        assertBooleanEdit(PropertyTypeDescriptor.Unknown)
    }

    @Test
    fun pendingBooleanSurvivesIdleFramesAndRepeatedClicks() {
        val type = PropertyTypeDescriptorId(1)
        val path = PropertyPathDto(emptyList())
        val property = Property(PropertyValue.Scalar(BoolVariant(false)), path, type)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(type to PropertyTypeDescriptor.Scalar(ClassKind.BOOL)))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }

        withImGui {
            val position = renderInputFrame(editor)
            repeat(3) {
                clickInput(editor, position)
                repeat(4) { renderInputFrame(editor) }
            }

            assertEquals(
                listOf(true, false, true).map { PropertyEdit.Set(BoolVariant(it)) },
                edits,
            )
        }
    }

    @Test
    fun pendingBooleanSurvivesUnchangedSnapshots() {
        val type = PropertyTypeDescriptorId(1)
        val path = PropertyPathDto(emptyList())
        val property = Property(PropertyValue.Scalar(BoolVariant(false)), path, type)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(type to PropertyTypeDescriptor.Scalar(ClassKind.BOOL)))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }

        withImGui {
            val position = renderInputFrame(editor)
            clickInput(editor, position)
            repeat(4) {
                editor.update(property, tree)
                renderInputFrame(editor)
            }
            clickInput(editor, position)

            assertEquals(
                listOf(PropertyEdit.Set(BoolVariant(true)), PropertyEdit.Set(BoolVariant(false))),
                edits,
            )
        }
    }

    @Test
    fun floatDescriptorEditsNumberUsingFloatPrecision() {
        val type = PropertyTypeDescriptorId(1)
        val path = PropertyPathDto(emptyList())
        val property = Property(PropertyValue.Scalar(NumVariant(0.0)), path, type)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(type to PropertyTypeDescriptor.Scalar(ClassKind.FLOAT)))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }
        withImGui {
            val (x, y) = renderInputFrame(editor)
            val io = ImGui.getIO()
            io.addMousePosEvent(x, y)
            renderInputFrame(editor)
            io.addMouseButtonEvent(0, true)
            renderInputFrame(editor)
            io.addMouseButtonEvent(0, false)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.LeftCtrl, true)
            io.addKeyEvent(ImGuiKey.A, true)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.A, false)
            io.addKeyEvent(ImGuiKey.LeftCtrl, false)
            io.addInputCharactersUTF8("1.2")
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.Enter, true)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.Enter, false)
            renderInputFrame(editor)
            assertEquals(PropertyEdit.Set(NumVariant(1.2f.toDouble())), edits.lastOrNull())
        }
    }

    @Test
    fun nullablePropertySendsNilWhenCleared() {
        val boolType = PropertyTypeDescriptorId(1)
        val nullableType = PropertyTypeDescriptorId(2)
        val path = PropertyPathDto(emptyList())
        val property = Property(PropertyValue.Scalar(BoolVariant(true)), path, nullableType)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(
            boolType to PropertyTypeDescriptor.Scalar(ClassKind.BOOL),
            nullableType to PropertyTypeDescriptor.Nullable(boolType),
        ))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }
        withImGui {
            val (x, y) = renderInputFrame(editor, nullButton = true)
            val io = ImGui.getIO()
            io.addMousePosEvent(x, y)
            renderInputFrame(editor, nullButton = true)
            io.addMouseButtonEvent(0, true)
            renderInputFrame(editor, nullButton = true)
            io.addMouseButtonEvent(0, false)
            renderInputFrame(editor, nullButton = true)
            assertEquals(listOf(PropertyEdit.Set(Nil)), edits)
        }
    }

    @Test
    fun nullStringCanBeEditedAndSubmitted() {
        val stringType = PropertyTypeDescriptorId(1)
        val nullableType = PropertyTypeDescriptorId(2)
        val path = PropertyPathDto(emptyList())
        val property = Property(null, path, nullableType)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(
            stringType to PropertyTypeDescriptor.Scalar(ClassKind.STRING),
            nullableType to PropertyTypeDescriptor.Nullable(stringType),
        ))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }

        withImGui {
            val position = renderInputFrame(editor, nullValue = true)
            clickInput(editor, position)
            repeat(2) { renderInputFrame(editor) }
            val io = ImGui.getIO()
            io.addInputCharactersUTF8("created")
            renderInputFrame(editor)
            assertTrue(edits.isEmpty())
            io.addKeyEvent(ImGuiKey.Enter, true)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.Enter, false)
            renderInputFrame(editor)

            assertEquals(listOf(PropertyEdit.Set(StringVariant("created"))), edits)
        }
    }

    @Test
    fun nullColorCanBeEditedAndSubmitted() {
        val colorType = PropertyTypeDescriptorId(1)
        val nullableType = PropertyTypeDescriptorId(2)
        val path = PropertyPathDto(emptyList())
        val property = Property(null, path, nullableType)
        val tree = PropertyTree(mapOf(path to property), emptyMap(), mapOf(
            colorType to PropertyTypeDescriptor.Scalar(ClassKind.COLOR),
            nullableType to PropertyTypeDescriptor.Nullable(colorType),
        ))
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", property, tree) { _, edit -> edits += edit }

        withImGui {
            val position = renderInputFrame(editor, nullValue = true)
            clickInput(editor, position)
            repeat(3) {
                editor.update(property, tree)
                renderInputFrame(editor)
            }
            val io = ImGui.getIO()
            io.addKeyEvent(ImGuiKey.LeftCtrl, true)
            io.addKeyEvent(ImGuiKey.A, true)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.A, false)
            io.addKeyEvent(ImGuiKey.LeftCtrl, false)
            io.addInputCharactersUTF8("128")
            renderInputFrame(editor)
            assertTrue(edits.isEmpty())
            io.addKeyEvent(ImGuiKey.Enter, true)
            renderInputFrame(editor)
            io.addKeyEvent(ImGuiKey.Enter, false)
            renderInputFrame(editor)

            assertEquals(listOf(PropertyEdit.Set(Color(128, 255, 255).encodeToTaggedVariant())), edits)
        }
    }

    private fun assertBooleanEdit(descriptor: PropertyTypeDescriptor) {
        val reference = PropertyReference(1)
        val recordType = PropertyTypeDescriptorId(1)
        val boolType = PropertyTypeDescriptorId(2)
        val rootPath = PropertyPathDto(emptyList())
        val flagPath = rootPath.withSegment(PropertyPathDto.Segment.Field("enabled"))
        val root = Property(PropertyValue.Reference(reference), rootPath, recordType)
        val flag = Property(PropertyValue.Scalar(BoolVariant(false)), flagPath, boolType)
        val tree = PropertyTree(
            mapOf(rootPath to root, flagPath to flag),
            mapOf(reference to PropertyCompound.Record(mapOf("enabled" to flag))),
            mapOf(
                recordType to PropertyTypeDescriptor.Record("test.Node", emptyList()),
                boolType to descriptor,
            ),
        )
        var editedProperty: Property? = null
        var edit: PropertyEdit? = null
        val editor = PropertyEditor("test", root, tree) { property, operation ->
            editedProperty = property
            edit = operation
        }
        editor.expandAll = true

        withImGui {
            val (x, y) = renderInputFrame(editor)
            val io = ImGui.getIO()
            io.addMousePosEvent(x, y)
            renderInputFrame(editor)
            io.addMouseButtonEvent(0, true)
            renderInputFrame(editor)
            io.addMouseButtonEvent(0, false)
            renderInputFrame(editor)

            assertEquals(flag, editedProperty)
            assertEquals(PropertyEdit.Set(BoolVariant(true)), edit)
        }
    }

    @Test
    fun enumBeforeFollowingRowsDoesNotSendEdits() {
        val reference = PropertyReference(1)
        val recordType = PropertyTypeDescriptorId(1)
        val enumType = PropertyTypeDescriptorId(2)
        val boolType = PropertyTypeDescriptorId(3)
        val rootPath = PropertyPathDto(emptyList())
        val enumPath = rootPath.withSegment(PropertyPathDto.Segment.Field("mode"))
        val flagPath = rootPath.withSegment(PropertyPathDto.Segment.Field("enabled"))
        val root = Property(PropertyValue.Reference(reference), rootPath, recordType)
        val mode = Property(PropertyValue.Scalar(StringVariant("FIRST")), enumPath, enumType)
        val flag = Property(PropertyValue.Scalar(BoolVariant(true)), flagPath, boolType)
        val tree = PropertyTree(
            listOf(root, mode, flag).associateBy { it.path },
            mapOf(reference to PropertyCompound.Record(linkedMapOf("mode" to mode, "enabled" to flag))),
            mapOf(
                recordType to PropertyTypeDescriptor.Record("test.Node", emptyList()),
                enumType to PropertyTypeDescriptor.Enum("test.Mode", listOf("FIRST", "SECOND")),
                boolType to PropertyTypeDescriptor.Scalar(ClassKind.BOOL),
            ),
        )
        val edits = mutableListOf<PropertyEdit>()
        val editor = PropertyEditor("test", root, tree) { _, edit -> edits += edit }
        editor.expandAll = true

        withImGui {
            repeat(3) { renderFrame(editor, expectedLastRow = 2) }
            assertTrue(edits.isEmpty())
        }
    }

    @Test
    fun selectingEnumValueSendsOneEdit() {
        assertEnumEdit(nullable = false)
    }

    @Test
    fun nullableEnumDescriptorUsesComboForStringVariant() {
        assertEnumEdit(nullable = true)
    }

    private fun assertEnumEdit(nullable: Boolean) {
        val enumType = PropertyTypeDescriptorId(1)
        val nullableType = PropertyTypeDescriptorId(2)
        val path = PropertyPathDto(emptyList())
        val property = Property(PropertyValue.Scalar(StringVariant("FIRST")), path, if (nullable) nullableType else enumType)
        val tree = PropertyTree(
            mapOf(path to property),
            emptyMap(),
            mapOf(
                enumType to PropertyTypeDescriptor.Enum("test.Mode", listOf("FIRST", "SECOND")),
                nullableType to PropertyTypeDescriptor.Nullable(enumType),
            ),
        )
        val edits = mutableListOf<Pair<Property, PropertyEdit>>()
        val editor = PropertyEditor("test", property, tree) { editedProperty, edit ->
            edits += editedProperty to edit
        }

        withImGui {
            val (combo, secondItem) = renderEnumFrame(editor)
            val io = ImGui.getIO()
            io.addMousePosEvent(combo.first, combo.second)
            renderEnumFrame(editor)
            io.addMouseButtonEvent(0, true)
            renderEnumFrame(editor)
            io.addMouseButtonEvent(0, false)
            renderEnumFrame(editor)
            io.addMousePosEvent(secondItem.first, secondItem.second)
            renderEnumFrame(editor)
            io.addMouseButtonEvent(0, true)
            renderEnumFrame(editor)
            io.addMouseButtonEvent(0, false)
            renderEnumFrame(editor)
            renderEnumFrame(editor)

            assertEquals(
                listOf(property to PropertyEdit.Set(StringVariant("SECOND"))),
                edits,
            )
        }
    }

    private inline fun withImGui(block: () -> Unit) {
        ImGui.createContext()
        try {
            val io = ImGui.getIO()
            io.setIniFilename(null)
            io.setDisplaySize(800f, 600f)
            io.setDeltaTime(1f / 60f)
            io.fonts.addFontDefault()
            assertTrue(io.fonts.build())
            block()
        } finally {
            ImGui.destroyContext()
        }
    }

    private fun renderInputFrame(
        editor: PropertyEditor,
        nullButton: Boolean = false,
        nullValue: Boolean = false,
    ): Pair<Float, Float> {
        ImGui.newFrame()
        ImGui.setNextWindowPos(0f, 0f)
        ImGui.setNextWindowSize(700f, 500f)
        ImGui.begin("Property test")
        assertTrue(ImGui.beginTable("voice", 3))
        var nullPosition: Pair<Float, Float>? = null
        editor.renderRoot("root") {
            if (nullValue) {
                val column = ImGui.tableGetColumnIndex()
                ImGui.tableSetColumnIndex(2)
                val cursor = ImGui.getCursorScreenPos()
                nullPosition = cursor.x + ImGui.getStyle().framePaddingX to cursor.y + ImGui.getTextLineHeight() / 2f
                ImGui.tableSetColumnIndex(column)
            }
        }
        val min = ImGui.getItemRectMin()
        val max = ImGui.getItemRectMax()
        // EndTable оставляет прямоугольник вложенной таблицы; кнопка null находится у её правого края.
        val centerX = if (nullButton) {
            max.x - ImGui.getStyle().cellPaddingX - ImGui.calcTextSize("null").x / 2f - ImGui.getStyle().framePaddingX
        } else {
            min.x + ImGui.getStyle().cellPaddingX + ImGui.getFrameHeight() / 2f
        }
        val center = centerX to (min.y + max.y) / 2f
        ImGui.endTable()
        ImGui.end()
        ImGui.render()
        return if (nullValue) requireNotNull(nullPosition) else center
    }

    private fun clickInput(editor: PropertyEditor, position: Pair<Float, Float>) {
        val io = ImGui.getIO()
        io.addMousePosEvent(position.first, position.second)
        renderInputFrame(editor)
        io.addMouseButtonEvent(0, true)
        renderInputFrame(editor)
        io.addMouseButtonEvent(0, false)
        renderInputFrame(editor)
    }

    private fun renderEnumFrame(editor: PropertyEditor): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        ImGui.newFrame()
        ImGui.setNextWindowPos(0f, 0f)
        ImGui.setNextWindowSize(700f, 500f)
        ImGui.begin("Property test")
        assertTrue(ImGui.beginTable("voice", 3))
        editor.renderRoot("root")
        val min = ImGui.getItemRectMin()
        val max = ImGui.getItemRectMax()
        val combo = min.x + 8f to (min.y + max.y) / 2f
        val secondItem = min.x + 8f to max.y + 3f + ImGui.getTextLineHeightWithSpacing() * 1.5f
        ImGui.endTable()
        ImGui.end()
        ImGui.render()
        return combo to secondItem
    }

    private fun renderFrame(editor: PropertyEditor, expectedLastRow: Int) {
        ImGui.newFrame()
        ImGui.setNextWindowSize(700f, 500f)
        ImGui.begin("Property test")
        assertTrue(ImGui.beginTable("voice", 3))
        editor.renderRoot("root") { assertEquals(0, ImGui.tableGetColumnIndex()) }
        assertEquals(expectedLastRow, ImGui.tableGetRowIndex())
        ImGui.endTable()
        ImGui.end()
        ImGui.render()
        assertTrue(ImGui.getDrawData().totalVtxCount > 0)
    }
}
