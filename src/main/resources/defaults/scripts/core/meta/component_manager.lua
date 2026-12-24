---@meta

--- Этот файл нужен для поддержки LuaLS-аннотаций.
--- Не импортируйте его, так как он может сломать поведение скриптов.

---@class ComponentManager
local component_manager = {}

---@return Entity
function component_manager:add_entity() end

--- Пройтись по всем сущностям хранилища, имеющим компоненты из types.
--- Компоненты передаются в порядке types.
---@param types ComponentTypeHolder[]
---@param fun fun(manager: ComponentManager, entity: Entity, ...)
function component_manager:iterate(types, fun) end

---@class Scene : ComponentManager
