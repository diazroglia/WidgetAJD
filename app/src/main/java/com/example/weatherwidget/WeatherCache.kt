package com.example.weatherwidget

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

object WeatherCache {
    private const val PREFS_NAME = "weather_cache_v4"
    private const val KEY_WEATHER = "weather"

    private val gson = Gson()

    data class CachedWeather(
        val temperature: Int,
        val weatherCode: Int,
        val feelsLike: Int,
        val humidity: Int,
        val windSpeed: Double, // m/s
        val cityName: String,
        val daily: List<DailyForecast>, // index 0 is today
        val lastUpdate: Long
    ) {
        val today: DailyForecast? get() = daily.firstOrNull()
    }

    fun saveWeather(context: Context, weather: WeatherResponse, cityName: String): CachedWeather {
        val cached = CachedWeather(
            temperature = weather.current.temperature.toInt(),
            weatherCode = weather.current.weatherCode,
            feelsLike = weather.current.apparentTemperature.toInt(),
            humidity = weather.current.humidity.toInt(),
            windSpeed = weather.current.windSpeed,
            cityName = cityName,
            daily = weather.daily,
            lastUpdate = System.currentTimeMillis()
        )
        prefs(context).edit().putString(KEY_WEATHER, gson.toJson(cached)).apply()
        return cached
    }

    fun getCachedWeather(context: Context): CachedWeather? {
        val json = prefs(context).getString(KEY_WEATHER, null) ?: return null
        return try {
            gson.fromJson(json, CachedWeather::class.java)
        } catch (e: Exception) {
            null
        }
    }

    /** Preferences backing the cache; listen to them to repaint when a refresh lands. */
    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
