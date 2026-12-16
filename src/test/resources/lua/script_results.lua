return {
    boolean_true = function() return true end,
    boolean_false = function() return false end,
    wrong_boolean = function() return "false" end,
    no_result = function() end,
    string_list = function() return { "first", "second" } end,
    integer_list = function() return { 12, 34 } end,
    nested_lists = function() return { { 12, 34 }, {} } end,
    sum_arguments = function(first, second) return first + second end,
    empty_list = function() return {} end,
    numeric_string_list = function() return { "first", 12 } end,
    boolean_string_list = function() return { "first", false } end,
    mixed_list = function() return { "first", name = "ignored" } end,
    variant_result = function()
        return { enabled = true, items = { "first", "second" } }
    end,
    unsupported_result = function() return function() end end,
    cyclic_result = function()
        local result = {}
        result.self = result
        return result
    end,
    execution_error = function() error("script failure") end,
}
