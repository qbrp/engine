local function head()
    return engine.game_session.texture.look {
        id = "typing",
        title = "Typing look",
        skin = { url = "https://example.com/typing.png" },
        description = "Typing indicator",
        base = false,
    }
end

return {
    resolve = function(context)
        assert(context.pipeline.id == "test/speech")
        assert(context.pipeline.name == "Speech")
        assert(context.pipeline.color.red == 12)
        assert(context.pipeline.indicator_range == 32)
        assert(context.player_id == "00000000-0000-0000-0000-000000000001")
        assert(context.player == nil or context.player.uuid == context.player_id)
        return { text = "<gold>Typing speaker</gold>", head = head() }
    end,
    hide = function()
        return nil
    end,
    invalid_results = function()
        return {
            false,
            {},
            { text = 123, head = head() },
            { text = "Missing head" },
            { text = "Invalid head", head = {} },
        }
    end,
}
