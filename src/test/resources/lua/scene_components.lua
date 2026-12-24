return function(world, scene, script_type, native_type)
    assert(type(world.add_entity) == "function" and type(scene.add_entity) == "function")
    assert(type(world.iterate) == "function" and type(scene.iterate) == "function")
    assert(world.scene == nil)
    assert(scene.emit == nil and scene.invoke_command == nil)

    local gameplay = world:add_entity()
    local node = scene:add_entity()
    assert(gameplay.id.index == node.id.index)
    assert(gameplay.id.generation == node.id.generation)
    assert(gameplay.world == world and gameplay.ecs == world)
    assert(node.scene == scene and node.ecs == scene)

    local gameplay_data = { value = 5 }
    local scene_data = { value = 10 }
    gameplay:set_component(script_type, gameplay_data)
    node:set_component(script_type, scene_data)
    gameplay:set_component(native_type, { kg = 20 })
    node:set_component(native_type, { kg = 30 })

    local count = 0
    scene:iterate({ script_type, native_type }, function(manager, entity, data, mass)
        assert(manager == scene and entity == node)
        assert(data == scene_data and mass.kg == 30)
        assert(entity:get_component(native_type) == mass)
        data.value = 11
        entity:mark_updated(script_type)
        count = count + 1
    end)
    assert(count == 1)

    local gameplay_count = 0
    world:iterate({ script_type, native_type }, function(manager, entity, data, mass)
        assert(manager == world and entity == gameplay)
        assert(data == gameplay_data and mass.kg == 20)
        assert(entity:get_component(native_type) == mass)
        gameplay_count = gameplay_count + 1
    end)
    assert(gameplay_count == 1)

    assert(node:require_component(script_type).value == 11)
    assert(gameplay:require_component(script_type).value == 5)
    assert(gameplay:require_component(native_type).kg == 20)
    assert(node:has_component(script_type))

    local listed = false
    for _, data in pairs(node:list_components()) do
        if data == scene_data then listed = true end
    end
    assert(listed)

    assert(node:remove_component(native_type).kg == 30)
    assert(not node:has_component(native_type))
    assert(gameplay:has_component(native_type))
    node:destroy()
    assert(not node:exists() and gameplay:exists())
    return gameplay, node
end
