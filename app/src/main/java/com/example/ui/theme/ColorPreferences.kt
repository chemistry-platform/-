package com.example.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.colorPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "custom_color_prefs"
)

@Serializable
data class SavedColorPalette(
    val id: String,
    val name: String,
    val colors: Map<String, Int> = emptyMap()
)

@Serializable
data class ColorCustomizationState(
    val activeOverrides: Map<ColorRole, Int> = emptyMap(),
    val recentColors: List<Int> = emptyList(),
    val savedPalettes: List<SavedColorPalette> = emptyList(),
    val activePaletteId: String? = null
)

class ColorPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(ColorCustomizationState())
    val state: StateFlow<ColorCustomizationState> = _state.asStateFlow()

    init {
        scope.launch {
            runCatching {
                val prefs = appContext.colorPrefsDataStore.data.first()
                _state.value = decodeState(prefs)
            }
        }
    }

    private fun decodeState(prefs: Preferences): ColorCustomizationState {
        val rawOverrides = prefs[KEY_ACTIVE_OVERRIDES].orEmpty()
        val overrides = mutableMapOf<ColorRole, Int>()
        if (rawOverrides.isNotBlank()) {
            runCatching {
                val map = json.decodeFromString<Map<String, Int>>(rawOverrides)
                map.forEach { (k, v) ->
                    ColorRole.fromKey(k)?.let { role -> overrides[role] = v }
                }
            }
        }

        val recent = prefs[KEY_RECENT_COLORS].orEmpty()
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<List<Int>>(it) }.getOrNull() }
            .orEmpty()

        val palettes = prefs[KEY_SAVED_PALETTES].orEmpty()
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<List<SavedColorPalette>>(it) }.getOrNull() }
            .orEmpty()

        val activeId = prefs[KEY_ACTIVE_PALETTE_ID]?.takeIf { it.isNotBlank() }
        return ColorCustomizationState(
            activeOverrides = overrides,
            recentColors = recent,
            savedPalettes = palettes,
            activePaletteId = activeId
        )
    }

    private fun persistState(newState: ColorCustomizationState) {
        _state.value = newState
        scope.launch {
            appContext.colorPrefsDataStore.edit { prefs ->
                val rawMap = newState.activeOverrides.entries.associate { (k, v) -> k.key to v }
                prefs[KEY_ACTIVE_OVERRIDES] = json.encodeToString(rawMap)
                prefs[KEY_RECENT_COLORS] = json.encodeToString(newState.recentColors.take(8))
                prefs[KEY_SAVED_PALETTES] = json.encodeToString(newState.savedPalettes)
                val activeId = newState.activePaletteId
                if (activeId.isNullOrBlank()) {
                    prefs.remove(KEY_ACTIVE_PALETTE_ID)
                } else {
                    prefs[KEY_ACTIVE_PALETTE_ID] = activeId
                }
            }
        }
    }

    fun setRoleColor(role: ColorRole, argb: Int) {
        val cur = _state.value
        val updatedOverrides = cur.activeOverrides.toMutableMap().apply {
            put(role, argb)
        }
        val updatedRecent = (listOf(argb) + cur.recentColors.filterNot { it == argb }).take(8)
        persistState(
            cur.copy(
                activeOverrides = updatedOverrides,
                recentColors = updatedRecent,
                activePaletteId = null
            )
        )
    }

    fun resetRoleColor(role: ColorRole) {
        val cur = _state.value
        if (!cur.activeOverrides.containsKey(role)) return
        val updated = cur.activeOverrides.toMutableMap().apply { remove(role) }
        persistState(cur.copy(activeOverrides = updated, activePaletteId = null))
    }

    fun resetAllColors() {
        val cur = _state.value
        persistState(cur.copy(activeOverrides = emptyMap(), activePaletteId = null))
    }

    fun createPalette(name: String): SavedColorPalette? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val cur = _state.value
        val palette = SavedColorPalette(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            colors = cur.activeOverrides.entries.associate { (k, v) -> k.key to v }
        )
        persistState(
            cur.copy(
                savedPalettes = cur.savedPalettes + palette,
                activePaletteId = palette.id
            )
        )
        return palette
    }

    fun renamePalette(paletteId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val cur = _state.value
        val updated = cur.savedPalettes.map { p ->
            if (p.id == paletteId) p.copy(name = trimmed) else p
        }
        persistState(cur.copy(savedPalettes = updated))
    }

    fun deletePalette(paletteId: String) {
        val cur = _state.value
        persistState(
            cur.copy(
                savedPalettes = cur.savedPalettes.filterNot { it.id == paletteId },
                activePaletteId = if (cur.activePaletteId == paletteId) null else cur.activePaletteId
            )
        )
    }

    fun selectPalette(paletteId: String) {
        val cur = _state.value
        val target = cur.savedPalettes.firstOrNull { it.id == paletteId } ?: return
        val restored = mutableMapOf<ColorRole, Int>()
        target.colors.forEach { (k, v) ->
            ColorRole.fromKey(k)?.let { role -> restored[role] = v }
        }
        persistState(
            cur.copy(
                activeOverrides = restored,
                activePaletteId = target.id
            )
        )
    }

    fun exportCurrentPaletteCode(paletteName: String = "Custom"): String {
        val overrides = _state.value.activeOverrides
        return encodePaletteCode(paletteName, overrides)
    }

    fun exportPaletteCode(palette: SavedColorPalette): String {
        val map = mutableMapOf<ColorRole, Int>()
        palette.colors.forEach { (k, v) ->
            ColorRole.fromKey(k)?.let { role -> map[role] = v }
        }
        return encodePaletteCode(palette.name, map)
    }

    fun importPaletteCode(rawCode: String): Boolean {
        val parsed = decodePaletteCode(rawCode) ?: return false
        val (name, map) = parsed
        val cur = _state.value
        val palette = SavedColorPalette(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Imported" },
            colors = map.entries.associate { (k, v) -> k.key to v }
        )
        persistState(
            cur.copy(
                activeOverrides = map,
                savedPalettes = cur.savedPalettes + palette,
                activePaletteId = palette.id
            )
        )
        return true
    }

    companion object {
        private val KEY_ACTIVE_OVERRIDES = stringPreferencesKey("active_overrides_json")
        private val KEY_RECENT_COLORS = stringPreferencesKey("recent_colors_json")
        private val KEY_SAVED_PALETTES = stringPreferencesKey("saved_palettes_json")
        private val KEY_ACTIVE_PALETTE_ID = stringPreferencesKey("active_palette_id")
        private const val CODE_PREFIX = "ALM1"

        fun encodePaletteCode(name: String, overrides: Map<ColorRole, Int>): String {
            val cleanName = name.trim().replace("|", " ").replace(";", " ").ifBlank { "Palette" }
            val pairs = ColorRole.entries.mapNotNull { role ->
                overrides[role]?.let { argb ->
                    "${role.ordinal.toString(36)}=${String.format("%06X", argb and 0xFFFFFF)}"
                }
            }.joinToString(",")
            return "$CODE_PREFIX|$cleanName|$pairs"
        }

        fun decodePaletteCode(rawCode: String): Pair<String, Map<ColorRole, Int>>? {
            val trimmed = rawCode.trim()
            if (!trimmed.startsWith("$CODE_PREFIX|")) return null
            val parts = trimmed.split('|', limit = 3)
            if (parts.size < 3) return null
            val name = parts[1].trim().ifBlank { "Imported" }
            val entriesRaw = parts[2].trim()
            val out = mutableMapOf<ColorRole, Int>()
            if (entriesRaw.isNotEmpty()) {
                entriesRaw.split(',').forEach { token ->
                    val kv = token.split('=', limit = 2)
                    if (kv.size != 2) return@forEach
                    val idx = kv[0].trim().toIntOrNull(36) ?: return@forEach
                    val role = ColorRole.entries.getOrNull(idx) ?: return@forEach
                    val color = ContrastMath.parseHexColor(kv[1].trim()) ?: return@forEach
                    out[role] = ContrastMath.colorToArgbInt(color)
                }
            }
            return name to out
        }
    }
}
