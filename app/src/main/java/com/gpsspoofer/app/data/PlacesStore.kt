package com.gpsspoofer.app.data

import android.content.Context
import com.gpsspoofer.app.movement.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Place(val name: String, val position: LatLng, val time: Long = System.currentTimeMillis())

/** Saved favorites and the most recent teleports, stored as JSON in SharedPreferences. */
object PlacesStore {
    private const val PREFS = "places"
    private const val HISTORY_MAX = 30

    private val _favorites = MutableStateFlow<List<Place>>(emptyList())
    val favorites: StateFlow<List<Place>> = _favorites.asStateFlow()
    private val _history = MutableStateFlow<List<Place>>(emptyList())
    val history: StateFlow<List<Place>> = _history.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _favorites.value = decode(p.getString("favorites", null))
        _history.value = decode(p.getString("history", null))
    }

    fun addFavorite(context: Context, place: Place) {
        _favorites.value = listOf(place) + _favorites.value
        persist(context)
    }

    fun removeFavorite(context: Context, place: Place) {
        _favorites.value = _favorites.value - place
        persist(context)
    }

    fun recordVisit(context: Context, place: Place) {
        val rest = _history.value.filterNot { closeTo(it.position, place.position) }
        _history.value = (listOf(place) + rest).take(HISTORY_MAX)
        persist(context)
    }

    fun clearHistory(context: Context) {
        _history.value = emptyList()
        persist(context)
    }

    private fun closeTo(a: LatLng, b: LatLng) =
        kotlin.math.abs(a.lat - b.lat) < 1e-5 && kotlin.math.abs(a.lng - b.lng) < 1e-5

    private fun persist(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("favorites", encode(_favorites.value))
            .putString("history", encode(_history.value))
            .apply()
    }

    private fun encode(list: List<Place>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("name", it.name).put("lat", it.position.lat)
                .put("lng", it.position.lng).put("time", it.time))
        }
    }.toString()

    private fun decode(s: String?): List<Place> {
        if (s.isNullOrEmpty()) return emptyList()
        return runCatching {
            val arr = JSONArray(s)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Place(o.getString("name"), LatLng(o.getDouble("lat"), o.getDouble("lng")), o.optLong("time"))
            }
        }.getOrDefault(emptyList())
    }
}
