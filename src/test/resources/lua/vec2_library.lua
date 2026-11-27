local new = engine.vec_2.new

return {
    construction_and_fields = function()
        local zero = new()
        assert(type(zero) == "userdata")
        assert(zero.x == 0 and zero.y == 0)
        assert(new(2) == new(2, 0))
        local value = new(3, 4)
        value.x = 5
        value.y = -2
        assert(value == new(5, -2))
        assert(tostring(value) == "vec2(5.0, -2.0)")
        assert(getmetatable(value) == engine.vec_2.operator_functions)
        assert(value.copy == engine.vec_2.functions.copy)
    end,

    operators_preserve_operands = function()
        local a = new(3, 4)
        local b = new(1, -2)
        assert(a + b == new(4, 2))
        assert(a - b == new(2, 6))
        assert(-a == new(-3, -4))
        assert(a * 2 == new(6, 8))
        assert(2 * a == new(6, 8))
        assert(a / 2 == new(1.5, 2))
        assert(a ~= b)
        assert(a ~= {x = 3, y = 4})
        local sum = a + b
        sum.x = 99
        assert(a == new(3, 4) and b == new(1, -2))
    end,

    mutation_and_copy = function()
        local original = new(3, 4)
        local copy = original:copy()
        assert(copy:add(new(1, 2)) == nil)
        copy:sub(new(2, 1))
        copy:mul(2)
        copy:div(4)
        assert(copy == new(1, 2.5))
        assert(original == new(3, 4))
        copy:set(original)
        original.x = 9
        assert(copy == new(3, 4))
        copy:add(copy)
        assert(copy == new(6, 8))
        copy:sub(copy)
        assert(copy == new())
    end,

    geometry_and_normalization = function()
        local value = new(3, 4)
        assert(value:length_squared() == 25 and value:length() == 5)
        assert(value:dot(new(2, 1)) == 10)
        assert(value:distance_squared(new(6, 8)) == 25)
        assert(value:distance(new(6, 8)) == 5)
        local unit = value:normalized()
        assert(math.abs(unit.x - 0.6) < 1e-6)
        assert(math.abs(unit.y - 0.8) < 1e-6)
        assert(value == new(3, 4))
        value:normalize()
        assert(value == unit)
        assert(new():normalized() == new())
        local tiny = new(0.000001, 0)
        tiny:normalize()
        assert(tiny == new())
    end,

    interpolation = function()
        local start = new(2, 4)
        local target = new(6, 12)
        assert(start:lerped(target, 0) == start)
        assert(start:lerped(target, 1) == target)
        assert(start:lerped(target, 0.25) == new(3, 6))
        assert(start:lerped(target, 1.5) == new(8, 16))
        assert(start == new(2, 4))
        start:lerp(target, 0.5)
        assert(start == new(4, 8))
        assert(target == new(6, 12))
    end,

    invalid_arguments = function()
        local value = new(1, 2)
        local invalid = {
            function() new({}, 1) end,
            function() value.x = {} end,
            function() value.z = 3 end,
            function() return value + engine.vec_3.new(1, 2, 3) end,
            function() value:add({x = 1, y = 2}) end,
            function() return value * {} end,
        }
        for _, attempt in ipairs(invalid) do
            assert(not pcall(attempt))
        end
        assert(value == new(1, 2))
    end,
}
