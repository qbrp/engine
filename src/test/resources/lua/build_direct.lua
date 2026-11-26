local namespace = "lua_test"
local item = engine.id.new(namespace, "item")
local component = engine.id.new(namespace, "state")
local system = engine.id.new(namespace, "tick")

return {
    namespaces = {{
        id = namespace,
        item_prefabs = {{
            id = item,
            display_name = "Lua item",
            max_count = 7,
            assets = { default = "lua_test/model" },
            on_load = function() end,
        }},
        scripts = {{
            id = engine.id.new(namespace, "answer"),
            execute = function(value) return value + 2 end,
        }},
        components = {{
            id = component,
            persistent = true,
            replicating = true,
        }},
        systems = {{
            id = system,
            side = "both",
            query = { component },
            tick = function() end,
        }},
        chat_pipelines = {
            { id = "lua_test/speech", name = "Speech", color = engine.color.rgb(12, 34, 56), indicator_range = 32, default = true },
            { id = engine.id.new(namespace, "quiet"), name = "Quiet", color = engine.color.rgb(90, 80, 70, 128) },
            { id = engine.id.new(namespace, "emote"), name = "Emote", color = engine.color.gold, default = false },
        },
    }},
    listeners = {
        world_tick = function() end,
    },
    phases = {
        base = {
            name = "Lua phase",
            steps = {{ type = "system", system = system }},
        },
    },
    inventory_tab = {
        entries = {{ prefab_id = item, tooltip = { "First", "Second" } }},
    },
}
