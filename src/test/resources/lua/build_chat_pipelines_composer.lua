local context = ...
package.path = "defaults/scripts/?.lua"

require("core.util.table")
require("core.util.string")
require("core.util.math")
require("core.util.reports")

local declarations = require("core.composer.declarations")
package.preload["chat_test.chat_pipelines"] = function()
    return declarations.multiple {
        { id = "speech", name = "Speech", color = engine.color.rgb(12, 34, 56), default = true },
    }
end

package.preload["other_test.chat_pipelines"] = function()
    return declarations.multiple {
        { id = "whisper", name = "Whisper", color = engine.color.rgb(90, 80, 70):with_alpha(128) },
    }
end

local function module(namespace)
    local file = {
        kind = "file",
        name = "chat_pipelines.lua",
        path = "modules/" .. namespace .. "/chat_pipelines.lua",
    }
    return {
        namespace = namespace,
        namespaces = { namespace },
        allowed_namespaces = { [namespace] = true },
        dir = { files = function() return { file } end },
        resolve_id = function(self, id)
            return engine.id.new(self.namespace, (id:gsub("^/", "")))
        end,
    }
end

engine.MODULES_PATH = "modules"
engine.modules.enabled = { module("chat_test"), module("other_test") }

return require("core.composer.contents").build(context)
