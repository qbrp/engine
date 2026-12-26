return function(channels)
    assert(channels.is_empty)
    channels.ic = { name = "IC" }
    assert(channels.ic.name == "IC")
    assert(channels:contains_key("ic"))
    assert(channels:get("ic").name == "IC")
    assert(#channels == 1)
    channels.ooc = channels.ic
    assert(channels:to_table().ooc.name == "IC")
    channels.ic = nil
    assert(channels.ic == nil)
    assert(channels:remove("ooc").name == "IC")
    assert(channels:remove("missing") == nil)
    channels.admin = { name = "Admin" }
    channels:clear()
    assert(channels.is_empty)
end
