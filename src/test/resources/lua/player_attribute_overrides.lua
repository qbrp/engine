local root = assert(arg and arg[1], "Передайте путь к engine с модулями")
package.path = root .. "/scripts/?.lua;" .. root .. "/modules/?.lua;" .. package.path

engine = {
    id = { new = function(namespace, name) return { full = namespace .. "/" .. name } end },
    vec2 = { new = function(x, y) return { x = x or 0, y = y or 0 } end },
}

local builtin = {
    player_attributes = "attributes", player_inventory = "inventory", character = "character",
    movement_status = "movement", player_input = "input", player_mode = "mode",
    player_velocity = "velocity", mass = "mass", jump = "jump",
}
package.preload["core.components"] = function() return builtin end
package.preload["core.composer.components"] = function()
    return { definition = function(value) return value end }
end
package.preload["core.composer.declarations"] = function()
    return { multiple = function(value) return value end, single = function(value) return value end }
end
require("core.util.table")
require("core.util.math")

local components = require("player.attributes.components")
local listeners = require("player.attributes.listeners")
local systems = require("player.attributes.systems")
local movement_systems = require("player.movement.systems")
local defaults = require("player.attributes.defaults")
local operation = require("player.attributes.operations")
local api = require("player.attributes.api")

assert(components.overrides.persistent and components.overrides.replicating)
assert(not components.values.persistent and not components.values.replicating)
assert(systems[2].phase == "attributes" and systems[2].after == systems[1].id)
assert(systems[3].phase == nil and systems[3].after == movement_systems[1].id)

package.preload["core.composer.resolve"] = function()
    return { resolve_id_catching = function(context, module, category, draft, id) return id end }
end
local symbols = {}
for _, list in ipairs({ systems, movement_systems }) do
    for _, system in ipairs(list) do
        symbols[system.id] = { id = system.id, value = system }
    end
end
local phases = require("core.composer.phases").compose({
    reports = { report_error = function(self, report) error(report.message) end },
}, { systems = symbols })
local function execution_order(phase, order)
    order = order or {}
    for _, step in ipairs(phase.steps) do
        if step.type == "phase" then
            execution_order(step.phase, order)
        else
            order[#order + 1] = step.system
            order[step.system] = #order
        end
    end
    return order
end
local attribute_order = execution_order(phases.attributes)
local base_order = execution_order(phases.base)
assert(attribute_order["attributes/apply"] < attribute_order["attributes/resolve"])
assert(base_order["movement/apply"] < base_order["attributes/resolve_movement"])

local stored = {
    [builtin.player_attributes] = {},
    [builtin.player_inventory] = {},
    [builtin.player_mode] = { mode = "spectator", is_spectator = true },
    [builtin.mass] = { kg = 65 },
}
local updated = {}
local player = {
    get_component = function(self, type) return stored[type] end,
    require_component = function(self, type) return assert(stored[type]) end,
    has_component = function(self, type) return stored[type] ~= nil end,
    set_component = function(self, type, value) stored[type] = value end,
    mark_updated = function(self, type) updated[type] = (updated[type] or 0) + 1 end,
}
listeners.player_instantiate(player)
local values = stored[components.values]
local overrides = stored[components.overrides]
local attributes = stored[builtin.player_attributes]
assert(values and overrides and stored[components.modifiers])

values.speed = 0.25
overrides.speed = 0
overrides.gravity = 0
overrides.breasts_offset = { x = 1, y = 2 }
systems[1].tick(nil, player, values)
systems[2].tick(nil, player, attributes, values)
assert(attributes.speed == 0 and values.speed == 0.25)
assert(attributes.gravity == 0 and attributes.height == defaults.height)
assert(attributes.breasts_offset.x == 1 and attributes.breasts_offset.y == 2)

-- Повторная инициализация сохраняет загруженный компонент переопределений.
listeners.player_instantiate(player)
assert(stored[components.overrides] == overrides and overrides.speed == 0)
movement_systems[1].tick(nil, player, { stamina = 1 }, { is_sprinting = false }, values, attributes)
assert(values.speed ~= overrides.speed)
systems[3].tick(nil, player, attributes, values)
assert(attributes.speed == 0 and overrides.speed == 0)

local feedback = {}
local context = {
    actor = { player = player }, inputs = {},
    feedback = function(message) feedback[#feedback + 1] = message end,
}
local function execute(name, value)
    context.inputs = { attribute = name, value = value }
    operation.execute(context)
end

execute("speed", "1.5")
assert(overrides.speed == 1.5 and attributes.speed == 1.5)
execute("speed", "0")
assert(overrides.speed == 0 and attributes.speed == 0)
execute("speed", "default")
assert(overrides.speed == nil and attributes.speed == values.speed)
execute("gravity", "default")
assert(overrides.gravity == nil and attributes.gravity == defaults.gravity)
execute("breasts_offset", "3.5 -4")
assert(type(overrides.breasts_offset) == "table")
assert(overrides.breasts_offset.x == 3.5 and overrides.breasts_offset.y == -4)
assert(attributes.breasts_offset.x == 3.5 and attributes.breasts_offset.y == -4)
assert(attributes.breasts_offset ~= overrides.breasts_offset)

local before = updated[components.overrides]
execute("speed", "fast")
execute("speed", "1e9999")
execute("unknown", "10")
execute("breasts_offset", "3")
execute("breasts_offset", "3 inf")
assert(updated[components.overrides] == before)
assert(overrides.speed == nil and overrides.breasts_offset.x == 3.5)
assert(updated[builtin.player_attributes] == nil)
execute("breasts_offset", "default")
assert(overrides.breasts_offset == nil)
assert(attributes.breasts_offset.x == defaults.breasts_offset.x)
assert(attributes.breasts_offset.y == defaults.breasts_offset.y)

values.gravity = 0.4
api.resolve_attributes(player, values, attributes)
assert(attributes.gravity == 0.4 and overrides.gravity == nil)
print("Lua attribute overrides: passed")
