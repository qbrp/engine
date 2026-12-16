return {
    create_and_adjust = function()
        local original = engine.color.rgb(12, 34, 56)
        local translucent = engine.color.rgb(1, 2, 3, 4)
        local float_color = engine.color.rgbf(0.1, 0.5, 1, 0.25)
        local opaque_float = engine.color.rgbf(0, 0, 0)
        local adjusted = original:with_alpha(17)
        local adjusted_float = original:with_alpha_f(0.5)
        assert(original:with_alphaf(0.5) == adjusted_float)
        local adjusted_other = original.with_alpha(translucent, 80)

        assert(original.alpha == 255)
        assert(original == engine.color.rgb(12, 34, 56))
        assert(original.missing == nil)
        assert(not pcall(function() original.red = 1 end))
        assert(not pcall(original.with_alpha, 17))

        return { original, translucent, float_color, opaque_float, adjusted, adjusted_float, adjusted_other }
    end,

    rejects_invalid_channels = function()
        local c = engine.color
        assert(type(c.black.with_alpha) == "function")
        assert(type(c.black.with_alpha_f) == "function")
        return not pcall(c.rgb, -1, 0, 0)
            and not pcall(c.rgb, 256, 0, 0)
            and not pcall(c.rgb, 0.5, 0, 0)
            and not pcall(c.rgb, 0, 0, 0, 256)
            and not pcall(c.rgbf, -0.01, 0, 0)
            and not pcall(c.rgbf, 0, 1.01, 0)
            and not pcall(c.rgbf, 0, 0, math.huge)
            and not pcall(c.rgbf, 0, 0, math.huge - math.huge)
            and not pcall(function() c.black:with_alpha(-1) end)
            and not pcall(function() c.black:with_alpha_f(1.01) end)
    end,

    round_trip_color = function()
        return engine.color.rgb(7, 8, 9, 10)
    end,
}
