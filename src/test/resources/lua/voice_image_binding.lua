local access, ready = engine.component.get_binding("core/voice/image")
assert(ready and access ~= nil)
local voice_type = { access = access }

return {
    get = function(entity)
        return entity:require_component(voice_type)
    end,
    as_properties = function(image, volume)
        return image:as_properties(volume)
    end,
}
