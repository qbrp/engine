---@meta

--- Этот файл нужен для поддержки LuaLS-аннотаций.
--- Не импортируйте его, так как он может сломать поведение скриптов.

---@alias WorldId string

---@class World : ComponentManager
---@field id WorldId идентификатор типа namespace:id (например minecraft:overworld)
---@field is_client boolean
---@field players Player[] (!) при получении значение аллоцируется новый список
---@field scene Scene? сцена текущей клиентской сессии
world = {}

---@alias DynamicVoxel Entity
---@alias DynamicVoxelError
---| '"chunk_not_loaded"'
---| '"position_occupied"'

--- Создать сущность динамического вокселя на позиции `pos`
---@param pos Vec3
---@param networked boolean? true
---@return DynamicVoxel? voxel
---@return DynamicVoxelError? error
function world:add_dynamic_voxel(pos, networked) end

---@param position Vec3
---@return DynamicVoxel?
function world:get_dynamic_voxel(position) end

---@param event Component
---@param type ComponentTypeHolder
---@param networked boolean? false
---@return Entity
function world:emit(type, event, networked) end

---@param pos Vec3
---@param volume number
---@param max_volume number
---@param attenuation number
---@return AcousticResult
function world:simulate_acoustic(pos, volume, max_volume, attenuation) end