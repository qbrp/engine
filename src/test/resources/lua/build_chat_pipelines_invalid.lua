local colors = {
    { 1, 2, 3 },
    "red",
    123,
    false,
}

local invalid_namespace = chat_pipeline_case == 6
local color = colors[chat_pipeline_case]
if invalid_namespace then color = engine.color.rgb(12, 34, 56) end
return {
    namespaces = {{
        id = "lua_test",
        chat_pipelines = {{
            id = invalid_namespace and "other/speech" or "lua_test/speech",
            name = "Speech",
            color = color,
        }},
    }},
}
