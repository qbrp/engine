return function(world, entity, attributes)
    assert(type(attributes) == "table")
    assert(attributes.base == nil and attributes.custom == nil and attributes.effective == nil)
    assert(rawget(attributes, "speed") == expected_effective_speed)
    for _, name in ipairs({
        "height", "scale", "breasts_size", "breasts_bounce", "breasts_cleavage",
        "speed", "flying_speed", "jump_strength", "gravity",
    }) do
        assert(type(attributes[name]) == "number")
    end
    assert(attributes.breasts_offset.x ~= nil and attributes.breasts_offset.y ~= nil)
    attributes.speed = attributes.speed + 2
    phase_calls = (phase_calls or 0) + 1
end
