---@meta

--- Этот файл нужен для поддержки LuaLS-аннотаций.
--- Не импортируйте его, так как он может сломать поведение скриптов.

---@class TextLibrary
---@field text_node TextNode метатаблица
---@field literal fun(text: string): Literal
---@field style fun(options?: StyleOptions): Style
---@field click_event ClickEventLibrary
---@field hover_event HoverEventLibrary

---@class TextNode
---@field visit fun(self: TextNode, consumer: fun(node: TextNode): boolean)
--- Разделяет текст по строке, сохраняя стили и вложенность фрагментов.
---@field split fun(self: TextNode, delimiter: string): TextNode[]

---@class Literal : TextNode
---@field text string

---@class Fragment : TextNode
---@field style Style
---@field children TextNode[]
---@field kind string?

---@class TextNodeResolveContext
---@field game_session GameSession?

--- Хранит произвольные сериализуемые данные, на основе которых вычисляет содержание текста
---@class Dynamic : TextNode
---@field resolve fun(context: TextNodeResolveContext): TextNode

---@class StyleOptions
---@field color Color?
---@field bold boolean?
---@field italic boolean?
---@field underlined boolean?
---@field strikethrough boolean?
---@field obfuscated boolean?
---@field click_event ClickEvent?
---@field hover_event HoverEvent?
---@field insertion string?

--- with объединяет стили: заданные поля аргумента имеют приоритет, nil сохраняет исходное значение.
---@class Style : StyleOptions
---@field with fun(self: Style, style: Style|StyleOptions): Style

---@class ClickEventLibrary
---@field open_url fun(value: string): ClickEvent.OpenUrl
---@field run_command fun(value: string): ClickEvent.RunCommand
---@field suggest_command fun(value: string): ClickEvent.SuggestCommand
---@field copy fun(value: string): ClickEvent.Copy

---@class HoverEventLibrary
---@field show_text fun(value: string): HoverEvent.ShowText

---@class ClickEvent
---@field value string

---@class ClickEvent.OpenUrl : ClickEvent
---@field type "open_url"

---@class ClickEvent.RunCommand : ClickEvent
---@field type "run_command"

---@class ClickEvent.SuggestCommand : ClickEvent
---@field type "suggest_command"

---@class ClickEvent.Copy : ClickEvent
---@field type "copy"

---@class HoverEvent
---@field value string

---@class HoverEvent.ShowText : HoverEvent
---@field type "show_text"
