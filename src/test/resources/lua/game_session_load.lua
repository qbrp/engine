package.path = "defaults/scripts/?.lua"

local session = { main_player = {}, chat = {} }
engine.game_session = session
local calls = {}

local listeners = require("core.composer.listeners").merge({
    {
        game_session_load = function(game_session)
            assert(rawequal(game_session, engine.game_session))
            calls[#calls + 1] = "first"
        end,
    },
    {
        game_session_load = function(game_session)
            assert(rawequal(game_session, session))
            assert(game_session.main_player == session.main_player)
            calls[#calls + 1] = "second"
        end,
    },
})

assert(type(listeners.game_session_load) == "function")
assert(listeners.game_session_load(session) == nil)
assert(#calls == 2 and calls[1] == "first" and calls[2] == "second")

return { listeners = listeners }
