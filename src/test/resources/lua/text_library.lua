return {
    mini_message = function()
        local node = engine.text.mini_message("<red>Привет <bold>мир</bold></red>")
        assert(type(node) == "userdata")
        assert(node:string() == "Привет мир")
        local parts = node:split(" ")
        assert(parts[1]:string() == "Привет" and parts[2]:string() == "мир")
        return node
    end,

    literal = function()
        local node = engine.text.literal("Привет, мир")
        assert(type(node) == "userdata")
        assert(node.text == "Привет, мир")
        assert(node:string() == "Привет, мир")
        assert(node.missing == nil)
        assert(not pcall(function() node.text = "changed" end))

        local visited = 0
        engine.text.text_node.walk(node, function(child)
            assert(child == node)
            visited = visited + 1
            return true
        end)
        assert(visited == 1)

        local parts = node:split(", ")
        assert(#parts == 2)
        assert(parts[1].text == "Привет")
        assert(parts[2].text == "мир")
        parts[1]:walk(function(child)
            assert(child.text == "Привет")
            return true
        end)
        return node
    end,

    walk = function(node)
        local visited = {}
        node:walk(function(child)
            visited[#visited + 1] = child.kind or child.text
            return true
        end)

        local stopped = 0
        node:walk(function()
            stopped = stopped + 1
            return false
        end)
        assert(stopped == 1)
        return visited
    end,

    style = function(node)
        assert(node.kind == "styled")
        assert(#node.children == 2)
        assert(node.children[2].text == "text")
        local style = node.style
        assert(type(style) == "userdata")
        assert(style.color.red == 12 and style.color.alpha == 78)
        assert(style.bold == false and style.italic == true)
        assert(style.underlined == false and style.strikethrough == true)
        assert(style.obfuscated == false)
        assert(style.click_event.type == "run_command" and style.click_event.value == "/test")
        assert(style.hover_event.type == "show_text" and style.hover_event.value == "Подсказка")
        assert(style.insertion == "Вставка")
        assert(style.missing == nil and style.click_event.missing == nil and style.hover_event.missing == nil)
        assert(not pcall(function() style.bold = true end))

        local empty = node.children[1]
        assert(empty.kind == nil and #empty.children == 0)
        for _, field in ipairs({
            "color", "bold", "italic", "underlined", "strikethrough", "obfuscated",
            "click_event", "hover_event", "insertion",
        }) do
            assert(empty.style[field] == nil)
        end
        return node
    end,

    create_styles = function()
        local text = engine.text
        local original = text.style {
            color = engine.color.rgb(12, 34, 56, 78),
            bold = false,
            italic = true,
            underlined = false,
            strikethrough = true,
            obfuscated = false,
            click_event = text.click_event.run_command("/test"),
            hover_event = text.hover_event.show_text("Подсказка"),
            insertion = "Вставка",
        }
        local updated = original:with {
            color = engine.color.rgb(1, 2, 3),
            bold = true,
            italic = false,
            underlined = true,
            strikethrough = false,
            obfuscated = true,
            click_event = text.click_event.copy("copy"),
            hover_event = text.hover_event.show_text("Другая подсказка"),
            insertion = "",
        }
        local inherited = updated:with(text.style { bold = false })
        local unchanged = updated:with { bold = nil, insertion = nil }
        assert(updated:with(text.style()) == updated)

        local linked = text.style():with { click_event = text.click_event.open_url("https://example.com") }
        assert(linked.click_event.type == "open_url")
        local suggested = linked:with { click_event = text.click_event.suggest_command("/suggest") }
        assert(suggested.click_event.type == "suggest_command")
        assert(suggested.click_event.value == "/suggest")
        assert(not pcall(text.style, { bold = 1 }))
        assert(not pcall(function() original:with { italic = "true" } end))
        assert(not pcall(function() original:with(1) end))

        return { original, updated, inherited, text.style(), unchanged }
    end,

    resolve = function(node)
        assert(node.missing == nil)
        local resolved = node.resolve({})
        assert(resolved.text == "resolved")
        assert(resolved:string() == "resolved")
        assert(type(node.walk) == "function" and type(node.split) == "function" and type(node.string) == "function")
        return resolved
    end,
}
