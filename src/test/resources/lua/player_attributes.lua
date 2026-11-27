return {
    projection_and_layers = function(attributes)
        local effective = attributes.effective
        local base = attributes.base
        local custom = attributes.custom
        local default_speed = effective.speed
        assert(type(default_speed) == "number")
        assert(base.speed == nil and custom.speed == nil)
        base.speed = 1
        assert(effective.speed == 1)
        custom.speed = 3
        assert(effective.speed == 3 and base.speed == 1)
        base.speed = 2
        assert(effective.speed == 3)
        custom.speed = nil
        assert(effective.speed == 2 and custom.speed == nil)
        base.speed = nil
        base.speed = nil
        assert(effective.speed == default_speed)
        assert(base.speed == nil and custom.speed == nil)
    end,

    all_builtin_attributes = function(attributes, defaults)
        for name, value in pairs(defaults) do
            assert(attributes.effective[name] == value)
            assert(attributes.base[name] == nil and attributes.custom[name] == nil)
            attributes.base[name] = value
            attributes.custom[name] = value
            assert(attributes.base[name] == value)
            assert(attributes.custom[name] == value)
            assert(attributes.effective[name] == value)
        end
        assert(attributes.effective.flying_speed ~= nil)
        assert(attributes.effective.fly_speed == nil)
        assert(attributes.effective["core/speed"] == nil)
    end,

    vector_copies = function(attributes)
        local new = engine.vec_2.new
        local default = attributes.effective.breasts_offset
        default.x = 99
        assert(attributes.effective.breasts_offset == new())
        local offset = new(1, 2)
        attributes.base.breasts_offset = offset
        offset.x = 99
        assert(attributes.base.breasts_offset == new(1, 2))
        local base_copy = attributes.base.breasts_offset
        base_copy:add(new(3, 4))
        assert(attributes.base.breasts_offset == new(1, 2))
        attributes.custom.breasts_offset = {x = 3, y = 4}
        assert(attributes.effective.breasts_offset == new(3, 4))
        local effective_copy = attributes.effective.breasts_offset
        effective_copy.y = 99
        assert(attributes.effective.breasts_offset == new(3, 4))
        attributes.custom.breasts_offset = nil
        assert(attributes.effective.breasts_offset == new(1, 2))
    end,

    invalid_writes = function(attributes)
        attributes.base.speed = 2
        assert(attributes.unknown == nil)
        assert(attributes.effective.unknown == nil)
        assert(attributes.base.unknown == nil)
        assert(attributes.custom.unknown == nil)
        local attempts = {
            function() attributes.effective.speed = 3 end,
            function() attributes.effective.unknown = 3 end,
            function() attributes.effective = {} end,
            function() attributes.base = {} end,
            function() attributes.custom = nil end,
            function() attributes.speed = 3 end,
            function() attributes.base.unknown = 3 end,
            function() attributes.custom.unknown = 3 end,
            function() attributes.base.speed = false end,
            function() attributes.custom.speed = "fast" end,
            function() attributes.base.breasts_offset = 1 end,
            function() attributes.custom.breasts_offset = {x = 1} end,
            function() attributes.base.breasts_offset = engine.vec_3.new() end,
        }
        for _, attempt in ipairs(attempts) do
            assert(not pcall(attempt))
        end
        assert(attributes.base.speed == 2 and attributes.custom.speed == nil)
    end,
}
