package com.anywhere.mocklocation

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SavedLocation(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double
)

/** Id of the location currently being mocked (null = nothing running). */
object MockState {
    val activeId = MutableStateFlow<String?>(null)
}

/** Saves the user's locations on the device only (SharedPreferences, JSON). */
class LocationStore(context: Context) {
    private val prefs = context.getSharedPreferences("anywhere", Context.MODE_PRIVATE)

    fun load(): List<SavedLocation> = try {
        val arr = JSONArray(prefs.getString("locations", "[]") ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SavedLocation(o.getString("id"), o.getString("name"), o.getDouble("lat"), o.getDouble("lng"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<SavedLocation>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lng", it.lng))
        }
        prefs.edit().putString("locations", arr.toString()).apply()
    }
}
