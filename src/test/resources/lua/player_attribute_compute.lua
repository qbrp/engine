local root = assert(arg[1])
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
require("core.util.table")
require("core.util.math")
local systems, definitions, addons = {}, {}, {}
local ctx = {
    define_component = function(value) definitions[value.id] = value; return value end,
    define_system = function(value) systems[value.id] = value; return value end,
    define_item_prefab_addon = function(value) addons[value.id] = value; return value end,
}
for _, name in ipairs({ "modifiers", "overrides", "components" }) do
    package.preload["player.attributes." .. name] = function()
        return assert(loadfile(root .. "/modules/player/attributes/" .. name .. ".lua"))(ctx)
    end
end
local components = require("player.attributes.components")
local attributes = require("player.attributes.api")
local listeners = require("player.attributes.listeners")
local defaults = require("player.attributes.defaults")
local assign = require("player.attributes.systems")[1]
local movement = require("player.movement.systems")[1]
local collect = systems["attributes/held_modifiers"]
assert(not definitions.attribute_base_values)
assert(components.modifiers.persistent and components.overrides.persistent)
assert(assign.phase == nil and movement.phase == nil and collect.phase == nil)
assert(assign.after == collect.id and movement.after == assign.id)
local allowed_namespaces = { player = true }
for line in io.lines(root .. "/modules/player/module.yaml") do
    local namespace = line:match("^%s+%-%s+(player/[%w_/-]+)%s*$")
    if namespace then allowed_namespaces[namespace] = true end
end
local module = {
    resolve_id = function(self, reference)
        return "player/" .. reference
    end,
}
local symbols = {}
for _, system in ipairs({ collect, assign, movement }) do
    local id = module:resolve_id(system.id)
    local namespace = assert(id:match("^(.*)/[^/]+$"))
    assert(allowed_namespaces[namespace], "Undeclared system namespace: " .. namespace)
    symbols[id] = { id = id, value = system, module = module }
end
local phases = require("core.composer.phases").compose({
    reports = { report_error = function(self, report) error(report.message) end },
}, { systems = symbols })
local order = {}
local function visit(phase)
    for _, step in ipairs(phase.steps) do
        if step.type == "phase" then visit(step.phase)
        else order[#order + 1] = step.system end
    end
end
visit(phases.base)
assert(order[1] == module:resolve_id(collect.id))
assert(order[2] == module:resolve_id(assign.id))
assert(order[3] == module:resolve_id(movement.id))
local stored = {
    [builtin.player_attributes] = table.shallow_copy(defaults),
    [builtin.player_inventory] = {},
    [builtin.player_mode] = { mode = "default", is_spectator = false, is_game_master = false },
    [builtin.mass] = { kg = 65 },
    [builtin.character] = { appearance = { breastSize = 2 } },
}
local updated = {}
local player = {
    get_component = function(self, key) return stored[key] end,
    require_component = function(self, key) return assert(stored[key]) end,
    has_component = function(self, key) return stored[key] ~= nil end,
    set_component = function(self, key, value) stored[key] = value end,
    mark_updated = function(self, key) updated[key] = (updated[key] or 0) + 1 end,
}
listeners.player_instantiate(player)
local overrides = stored[components.overrides]
local modifiers = stored[components.modifiers]
listeners.player_instantiate(player)
assert(stored[components.overrides] == overrides)
local a, b = { full = "test/a" }, { full = "test/b" }
modifiers.gravity = {
    [b] = { operation = "multiply", value = 2 },
    [a] = { operation = "plus", value = 1 },
}
assert(attributes.compute(player, "gravity", 3) == 8)
assert(attributes.compute(player, "breasts_size") == 2)
overrides.gravity = 0
assert(attributes.compute(player, "gravity", 3) == 0)
overrides.gravity = nil
local effective = stored[builtin.player_attributes]
for tick = 1, 100 do
    assign.tick(nil, player, effective)
    assert(math.abs(effective.gravity - (defaults.gravity + 1) * 2) < 1e-8)
end
overrides.breasts_offset = { x = 1, y = 2 }
local offset = attributes.compute(player, "breasts_offset")
offset.x = 99
assert(overrides.breasts_offset.x == 1)
overrides.breasts_offset = nil
offset = attributes.compute(player, "breasts_offset")
offset.x = 99
assert(defaults.breasts_offset.x == 0)
local typed = {}
addons.held_attributes.handle({ report_error = error }, { held_attributes = { speed = "*2" } }, typed)
assert(typed[1].type == definitions.held_attribute_modifier)
local item = { get_component = function(self, key)
    assert(key == definitions.held_attribute_modifier)
    return typed[1].value
end }
stored[builtin.player_inventory].off_hand_item = item
collect.tick(nil, player, stored[builtin.player_inventory], modifiers)
assert(attributes.compute(player, "speed", 1) == 2)
local dirty = updated[components.modifiers]
collect.tick(nil, player, stored[builtin.player_inventory], modifiers)
assert(updated[components.modifiers] == dirty)
local status, input = { stamina = 1, intention = 1 }, { is_sprinting = false }
local settings = require("player.movement.settings")
local target = settings.primary_attributes.default.speed
    * settings.speed_multiplier(1, 1, false, 65, false, settings)
for tick = 1, 100 do
    assign.tick(nil, player, effective)
    movement.tick(nil, player, status, input, effective)
end
assert(math.abs(effective.speed - target * 2) < 1e-8)
overrides.speed = 0
movement.tick(nil, player, status, input, effective)
assert(effective.speed == 0)
overrides.speed = nil
stored[builtin.player_inventory].off_hand_item = nil
collect.tick(nil, player, stored[builtin.player_inventory], modifiers)
assert(attributes.compute(player, "speed", 1) == 1)
assert(modifiers.gravity[a] ~= nil)
for tick = 1, 100 do movement.tick(nil, player, status, input, effective) end
assert(math.abs(effective.speed - target) < 1e-8)
modifiers.jump_strength = { [a] = { operation = "plus", value = 2 } }
status.stamina = 0
movement.tick(nil, player, status, input, effective)
assert(effective.jump_strength == 0)
overrides.jump_strength = 1
movement.tick(nil, player, status, input, effective)
assert(effective.jump_strength == 1)
stored[builtin.character].appearance.breastSize = 3
assign.tick(nil, player, effective)
assert(effective.breasts_size == 3)
print("Player attribute compute: passed")
