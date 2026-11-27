package.path = "defaults/scripts/?.lua;" .. package.path
require("core.util.table")

return function(character, growth)
    local copy = table.deep_copy(character)
    copy.height = copy.height + growth
    return copy
end
