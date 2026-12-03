local etext = engine.text
local colors = {
    looc_bg = engine.color.rgb(201, 201, 255),
    looc_text = engine.color.rgb(160, 160, 204),
}

return function(content)
    return etext.build {
        style = { color = colors.looc_bg },
        children = {
            { text = "(( " },
            { text = "ʟ", style = { bold = true } },
            content:with_style { color = colors.looc_text },
            { text = " ))" },
        },
    }
end
