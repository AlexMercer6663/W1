package com.retrowave.player

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Все пользовательские настройки и данные (плейлисты, история, скрытые треки). */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("retrowave", Context.MODE_PRIVATE)

    fun observe(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp.registerOnSharedPreferenceChangeListener(l)

    fun stopObserving(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp.unregisterOnSharedPreferenceChangeListener(l)

    var sortKey: SortKey
        get() = try {
            SortKey.valueOf(sp.getString("sortKey", "TITLE") ?: "TITLE")
        } catch (e: Exception) {
            SortKey.TITLE
        }
        set(v) {
            sp.edit().putString("sortKey", v.name).apply()
        }

    var sortAsc: Boolean
        get() = sp.getBoolean("sortAsc", true)
        set(v) {
            sp.edit().putBoolean("sortAsc", v).apply()
        }

    var shuffle: Boolean
        get() = sp.getBoolean("shuffle", false)
        set(v) {
            sp.edit().putBoolean("shuffle", v).apply()
        }

    var repeatOne: Boolean
        get() = sp.getBoolean("repeatOne", false)
        set(v) {
            sp.edit().putBoolean("repeatOne", v).apply()
        }

    /** Прозрачность фона виджета: 0 = непрозрачный, 1 = без фона. */
    var widgetTransparency: Float
        get() = sp.getFloat("widgetTransparency", 1f)
        set(v) {
            sp.edit().putFloat("widgetTransparency", v).apply()
        }

    var lastTitle: String
        get() = sp.getString("lastTitle", "") ?: ""
        set(v) {
            sp.edit().putString("lastTitle", v).apply()
        }

    var lastArtist: String
        get() = sp.getString("lastArtist", "") ?: ""
        set(v) {
            sp.edit().putString("lastArtist", v).apply()
        }

    var lastUri: String
        get() = sp.getString("lastUri", "") ?: ""
        set(v) {
            sp.edit().putString("lastUri", v).apply()
        }

    var dark: Boolean
        get() = sp.getBoolean("dark", true)
        set(v) {
            sp.edit().putBoolean("dark", v).apply()
        }

    var themeIndex: Int
        get() = sp.getInt("themeIndex", 3)
        set(v) {
            sp.edit().putInt("themeIndex", v).apply()
        }

    /** 0 = авто (цвет текста), иначе ARGB. */
    var iconColor: Int
        get() = sp.getInt("iconColor", 0)
        set(v) {
            sp.edit().putInt("iconColor", v).apply()
        }

    var dim: Float
        get() = sp.getFloat("dim", 0.55f)
        set(v) {
            sp.edit().putFloat("dim", v).apply()
        }

    var bgPath: String?
        get() = sp.getString("bgPath", null)?.takeIf { File(it).exists() }
        set(v) {
            sp.edit().putString("bgPath", v).apply()
        }

    var hidden: Set<String>
        get() = sp.getStringSet("hidden", emptySet())?.toSet() ?: emptySet()
        set(v) {
            sp.edit().putStringSet("hidden", HashSet(v)).apply()
        }

    var excludedFolders: Set<String>
        get() = sp.getStringSet("excluded", emptySet())?.toSet() ?: emptySet()
        set(v) {
            sp.edit().putStringSet("excluded", HashSet(v)).apply()
        }

    var history: List<String>
        get() = (sp.getString("history", "") ?: "").split(",").filter { it.isNotEmpty() }
        set(v) {
            sp.edit().putString("history", v.joinToString(",")).apply()
        }

    /** Сколько раз прослушан каждый трек. */
    var playCounts: Map<String, Int>
        get() = try {
            val o = JSONObject(sp.getString("playCounts", "{}") ?: "{}")
            o.keys().asSequence().associateWith { o.getInt(it) }
        } catch (e: Exception) {
            emptyMap()
        }
        set(v) {
            val o = JSONObject()
            for ((id, n) in v) o.put(id, n)
            sp.edit().putString("playCounts", o.toString()).apply()
        }

    fun addPlay(id: String) {
        val all = playCounts
        playCounts = all + (id to (all[id] ?: 0) + 1)
    }

    var eqGains: FloatArray
        get() {
            val parts = (sp.getString("eq", "") ?: "").split(",")
            return FloatArray(EQ_BANDS.size) { parts.getOrNull(it)?.toFloatOrNull() ?: 0f }
        }
        set(v) {
            sp.edit().putString("eq", v.joinToString(",")).apply()
        }

    var playlists: List<Playlist>
        get() = try {
            val arr = JSONArray(sp.getString("playlists", "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ids = o.getJSONArray("ids")
                Playlist(o.getString("name"), (0 until ids.length()).map { ids.getString(it) })
            }
        } catch (e: Exception) {
            emptyList()
        }
        set(v) {
            val arr = JSONArray()
            for (p in v) {
                val o = JSONObject()
                o.put("name", p.name)
                o.put("ids", JSONArray(p.ids))
                arr.put(o)
            }
            sp.edit().putString("playlists", arr.toString()).apply()
        }
}
