package com.example.weatherwidget

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.work.WorkManager

/**
 * Multi-day forecast shown as a card over the home screen when the widget is tapped.
 * Renders from [WeatherCache] right away; if the cache is stale it asks the widget
 * worker for a refresh and repaints when the cache changes.
 */
class ForecastActivity : AppCompatActivity() {

    private var refreshing = false

    // Kept as a field: SharedPreferences only holds listeners weakly.
    private val cacheListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_forecast)

        // Taps outside the card land on the root or on the scroll view's margins.
        findViewById<View>(R.id.forecast_root).setOnClickListener { finish() }
        findViewById<View>(R.id.forecast_scroll).setOnClickListener { finish() }
        findViewById<View>(R.id.close_button).setOnClickListener { finish() }
        findViewById<View>(R.id.refresh_button).setOnClickListener {
            WeatherUpdateWorker.enqueueImmediateUpdate(this, replaceExisting = true)
        }
        findViewById<View>(R.id.settings_button).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }

        setStatLabel(R.id.stat_humidity, R.string.forecast_humidity)
        setStatLabel(R.id.stat_wind, R.string.forecast_wind)
        setStatLabel(R.id.stat_sunrise, R.string.forecast_sunrise)
        setStatLabel(R.id.stat_sunset, R.string.forecast_sunset)

        WorkManager.getInstance(this)
            .getWorkInfosForUniqueWorkLiveData(WeatherUpdateWorker.IMMEDIATE_WORK_NAME)
            .observe(this) { infos ->
                refreshing = infos.any { !it.state.isFinished }
                renderStatus(WeatherCache.getCachedWeather(this))
            }
    }

    override fun onStart() {
        super.onStart()
        WeatherCache.prefs(this).registerOnSharedPreferenceChangeListener(cacheListener)
        render()

        val lastUpdate = WeatherCache.getCachedWeather(this)?.lastUpdate ?: 0L
        if (System.currentTimeMillis() - lastUpdate > STALE_AFTER_MS) {
            WeatherUpdateWorker.enqueueImmediateUpdate(this)
        }
    }

    override fun onStop() {
        WeatherCache.prefs(this).unregisterOnSharedPreferenceChangeListener(cacheListener)
        super.onStop()
    }

    private fun render() {
        val weather = WeatherCache.getCachedWeather(this)
        renderStatus(weather)
        findViewById<View>(R.id.empty_text).visibility = if (weather == null) View.VISIBLE else View.GONE
        if (weather == null) return

        findViewById<TextView>(R.id.city_text).text = weather.cityName
        findViewById<TextView>(R.id.current_emoji).text = WeatherFormat.emoji(weather.weatherCode)
        findViewById<TextView>(R.id.current_temp).text = getString(R.string.temp_format, weather.temperature)
        findViewById<TextView>(R.id.current_condition).text = WeatherFormat.description(this, weather.weatherCode)

        val today = weather.today
        findViewById<TextView>(R.id.current_details).text = if (today != null) {
            getString(
                R.string.forecast_feels_like_range,
                weather.feelsLike,
                today.minTemp.toInt(),
                today.maxTemp.toInt()
            )
        } else {
            getString(R.string.feels_like_format, weather.feelsLike)
        }

        val empty = getString(R.string.forecast_empty_value)
        setStatValue(R.id.stat_humidity, getString(R.string.forecast_percent, weather.humidity))
        setStatValue(R.id.stat_wind, getString(R.string.forecast_kmh, WeatherFormat.windKmh(weather.windSpeed)))
        setStatValue(R.id.stat_sunrise, WeatherFormat.localTime(this, today?.sunriseTime) ?: empty)
        setStatValue(R.id.stat_sunset, WeatherFormat.localTime(this, today?.sunsetTime) ?: empty)

        renderDays(weather)
    }

    private fun renderDays(weather: WeatherCache.CachedWeather) {
        val container = findViewById<LinearLayout>(R.id.days_container)
        container.removeAllViews()
        val days = weather.daily.take(MAX_DAYS)
        if (days.isEmpty()) return

        // All bars share one scale so days can be compared at a glance.
        val scaleMin = days.minOf { it.minTemp }
        val scaleMax = days.maxOf { it.maxTemp }

        days.forEachIndexed { i, day ->
            val row = layoutInflater.inflate(R.layout.item_forecast_day, container, false)
            row.findViewById<TextView>(R.id.day_name).text =
                if (i == 0) getString(R.string.forecast_today) else WeatherFormat.shortDayName(day)
            row.findViewById<TextView>(R.id.day_date).text = WeatherFormat.shortDate(day)
            row.findViewById<TextView>(R.id.day_emoji).text = WeatherFormat.emoji(day.weatherCode)
            row.findViewById<TextView>(R.id.day_rain).text =
                if (day.precipitationProbability >= MIN_RAIN_PERCENT) {
                    getString(R.string.forecast_percent, day.precipitationProbability)
                } else {
                    ""
                }
            row.findViewById<TextView>(R.id.day_min).text = getString(R.string.temp_format, day.minTemp.toInt())
            row.findViewById<TextView>(R.id.day_max).text = getString(R.string.temp_format, day.maxTemp.toInt())
            row.findViewById<TempRangeBar>(R.id.day_range).setRange(
                scaleMin,
                scaleMax,
                day.minTemp,
                day.maxTemp,
                current = if (i == 0) weather.temperature.toDouble() else null
            )
            container.addView(row)
        }
    }

    private fun renderStatus(weather: WeatherCache.CachedWeather?) {
        findViewById<TextView>(R.id.updated_text).text = when {
            refreshing -> getString(R.string.forecast_updating)
            weather != null -> getString(
                R.string.forecast_updated_at,
                WeatherFormat.localTime(this, weather.lastUpdate)
            )
            else -> ""
        }
        findViewById<View>(R.id.refresh_button).alpha = if (refreshing) 0.4f else 1f
    }

    private fun setStatLabel(statId: Int, labelRes: Int) {
        findViewById<View>(statId).findViewById<TextView>(R.id.stat_label).setText(labelRes)
    }

    private fun setStatValue(statId: Int, value: String) {
        findViewById<View>(statId).findViewById<TextView>(R.id.stat_value).text = value
    }

    companion object {
        private const val MAX_DAYS = 6 // today + 5, all that the free Tomorrow.io plan returns
        private const val MIN_RAIN_PERCENT = 10
        private const val STALE_AFTER_MS = 30 * 60 * 1000L
    }
}
