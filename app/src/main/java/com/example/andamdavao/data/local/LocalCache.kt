package com.example.andamdavao.data.local

import android.content.Context
import com.example.andamdavao.data.model.EvacuationCenter
import com.example.andamdavao.data.model.PublicAnnouncement
import com.example.andamdavao.data.model.WeatherData

data class NotificationSettings(
    val emergencyAlerts: Boolean = true,
    val weatherWarnings: Boolean = true,
    val evacuationUpdates: Boolean = true,
    val vibration: Boolean = true
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** Last-known-good data so the app still shows something with no network. */
class LocalCache(context: Context) {

    data class Cached<T>(val value: T, val savedAtMillis: Long)

    private val prefs = context.applicationContext
        .getSharedPreferences("andam_cache", Context.MODE_PRIVATE)

    fun saveCenters(items: List<EvacuationCenter>) =
        save(KEY_CENTERS, JsonCodec.centersToJson(items))

    fun loadCenters(): Cached<List<EvacuationCenter>>? =
        load(KEY_CENTERS) { JsonCodec.centersFromJson(it) }

    fun saveAnnouncements(items: List<PublicAnnouncement>) =
        save(KEY_ANNOUNCEMENTS, JsonCodec.announcementsToJson(items))

    fun loadAnnouncements(): Cached<List<PublicAnnouncement>>? =
        load(KEY_ANNOUNCEMENTS) { JsonCodec.announcementsFromJson(it) }

    fun saveWeather(weather: WeatherData) =
        save(KEY_WEATHER, JsonCodec.weatherToJson(weather))

    fun loadWeather(): Cached<WeatherData>? =
        load(KEY_WEATHER) { JsonCodec.weatherFromJson(it) }

    fun loadGuestFavoriteIds(): Set<String> {
        val stored = prefs.getStringSet(KEY_GUEST_FAVORITES, null)
        if (stored != null) return stored.toSet()
        // One-time move of the old device-wide favorites into the guest set.
        val legacy = prefs.getStringSet(KEY_LEGACY_FAVORITES, emptySet()).orEmpty().toSet()
        prefs.edit()
            .putStringSet(KEY_GUEST_FAVORITES, legacy)
            .remove(KEY_LEGACY_FAVORITES)
            .apply()
        return legacy
    }

    fun saveGuestFavoriteIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_GUEST_FAVORITES, ids.toSet()).apply()
    }

    /** Null when this account has never signed in on this device. */
    fun loadFavoriteIds(uid: String): Set<String>? =
        prefs.getStringSet(favoriteKey(uid), null)?.toSet()

    fun saveFavoriteIds(uid: String, ids: Set<String>) {
        prefs.edit().putStringSet(favoriteKey(uid), ids.toSet()).apply()
    }

    fun clearFavoriteIds(uid: String) {
        prefs.edit().remove(favoriteKey(uid)).apply()
    }

    private fun favoriteKey(uid: String) = "favorite_ids_$uid"

    fun loadNotificationSettings(): NotificationSettings = NotificationSettings(
        emergencyAlerts = prefs.getBoolean(KEY_NOTIFY_EMERGENCY, true),
        weatherWarnings = prefs.getBoolean(KEY_NOTIFY_WEATHER, true),
        evacuationUpdates = prefs.getBoolean(KEY_NOTIFY_EVACUATION, true),
        vibration = prefs.getBoolean(KEY_NOTIFY_VIBRATION, true)
    )

    fun saveNotificationSettings(settings: NotificationSettings) {
        prefs.edit()
            .putBoolean(KEY_NOTIFY_EMERGENCY, settings.emergencyAlerts)
            .putBoolean(KEY_NOTIFY_WEATHER, settings.weatherWarnings)
            .putBoolean(KEY_NOTIFY_EVACUATION, settings.evacuationUpdates)
            .putBoolean(KEY_NOTIFY_VIBRATION, settings.vibration)
            .apply()
    }

    fun loadThemeMode(): ThemeMode =
        ThemeMode.fromName(prefs.getString(KEY_THEME_MODE, null))

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    /** Drops saved map/alert/weather data. Account and favorite ids stay on the device. */
    fun clearCachedData() {
        prefs.edit()
            .remove(KEY_CENTERS)
            .remove(KEY_CENTERS + TIME_SUFFIX)
            .remove(KEY_ANNOUNCEMENTS)
            .remove(KEY_ANNOUNCEMENTS + TIME_SUFFIX)
            .remove(KEY_WEATHER)
            .remove(KEY_WEATHER + TIME_SUFFIX)
            .apply()
    }

    private fun save(key: String, json: String) {
        prefs.edit()
            .putString(key, json)
            .putLong(key + TIME_SUFFIX, System.currentTimeMillis())
            .apply()
    }

    private fun <T> load(key: String, decode: (String) -> T): Cached<T>? {
        val json = prefs.getString(key, null) ?: return null
        return try {
            Cached(decode(json), prefs.getLong(key + TIME_SUFFIX, 0L))
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val KEY_CENTERS = "centers"
        const val KEY_ANNOUNCEMENTS = "announcements"
        const val KEY_WEATHER = "weather"
        const val KEY_GUEST_FAVORITES = "guest_favorite_ids"
        const val KEY_LEGACY_FAVORITES = "favorite_ids"
        const val KEY_NOTIFY_EMERGENCY = "notify_emergency"
        const val KEY_NOTIFY_WEATHER = "notify_weather"
        const val KEY_NOTIFY_EVACUATION = "notify_evacuation"
        const val KEY_NOTIFY_VIBRATION = "notify_vibration"
        const val KEY_THEME_MODE = "theme_mode"
        const val TIME_SUFFIX = "_saved_at"
    }
}
