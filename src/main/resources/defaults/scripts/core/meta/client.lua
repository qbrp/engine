1---@meta

--- Этот файл нужен для поддержки LuaLS-аннотаций.
--- Не импортируйте его, так как он может сломать поведение скриптов.

--- Игровая сессия клиента
---@class GameSession
---@field audio AudioLibrary
---@field texture TextureLibrary
---@field main_player Player
---@field chatLegacy Chat
---@field voice_blip fun(syllables: Syllable[], properties: VoiceProperties, start: integer): VoiceBlip
game_session = {}

---@class TextureLibrary
---@field look fun(look: Look): LookTextureReference

---@class LookTextureReference
---@field id string? идентификатор загруженной текстуры
