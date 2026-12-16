package com.example.weatherwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WeatherWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isNotEmpty()) {
            WeatherUpdateWorker.schedulePeriodicUpdates(context)
            WeatherUpdateWorker.enqueueImmediateUpdate(context)
        }
    }

    override fun onDisabled(context: Context) {
        WeatherUpdateWorker.cancelPeriodicUpdates(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                WeatherUpdateWorker.schedulePeriodicUpdates(context)
                WeatherUpdateWorker.enqueueImmediateUpdate(context, replaceExisting = true)
            }

            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                WeatherUpdateWorker.schedulePeriodicUpdates(context)
                WeatherUpdateWorker.enqueueImmediateUpdate(context)
            }

            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.example.weatherwidget.ACTION_REFRESH"

        suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }

        private suspend fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_weather)

            // Update Date — Full day name
            val dateFormat = SimpleDateFormat("EEEE, dd 'de' MMMM", Locale("es", "ES"))
            val now = Date()
            val formattedDate = dateFormat.format(now).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString()
            }
            views.setTextViewText(R.id.clock_text, formatClockTime(context, now))
            views.setTextViewText(R.id.date_text, formattedDate)

            // Setup refresh intent — use appWidgetId as requestCode for uniqueness
            val refreshIntent = Intent(context, WeatherWidget::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.refresh_button, refreshPendingIntent)

            // Setup click on widget to open the forecast screen — unique requestCode
            val forecastIntent = Intent(context, ForecastActivity::class.java)
            val forecastPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId + 1000, // Offset to avoid collision with refresh
                forecastIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_container, forecastPendingIntent)

            WeatherCache.getCachedWeather(context)?.let { cachedWeather ->
                applyCachedWeather(context, views, cachedWeather)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)

            try {
                val currentLocation = withTimeoutOrNull(4_000) {
                    LocationHelper.getCurrentLocation(context)
                }

                val (latitude, longitude, cityName) = if (currentLocation != null) {
                    val (lat, lon) = currentLocation
                    val city = LocationHelper.getCityName(context, lat, lon)
                        ?: context.getString(R.string.my_location)
                    LocationHelper.saveLocation(context, lat, lon, city)
                    LocationChangeGeofence.register(context, lat, lon)
                    Triple(lat, lon, city)
                } else {
                    LocationHelper.getSavedLocation(context)
                        ?: Triple(-34.9011, -56.1645, context.getString(R.string.fallback_city))
                }

                val weatherData = WeatherRepository.getCurrentWeather(latitude, longitude)
                android.util.Log.d("WeatherWidget", "Response: $weatherData")

                applyFreshWeather(context, views, weatherData, cityName)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                android.util.Log.e("WeatherWidget", "Error fetching weather: ${e.javaClass.simpleName}: ${e.message}", e)

                val cachedWeather = WeatherCache.getCachedWeather(context)
                if (cachedWeather != null) {
                    applyCachedWeather(context, views, cachedWeather)
                } else {
                    views.setTextViewText(R.id.location_text, context.getString(R.string.widget_error))
                    val errorMsg = when {
                        e is java.net.UnknownHostException -> context.getString(R.string.no_internet)
                        e.message?.contains("Unable to resolve host") == true -> context.getString(R.string.no_internet)
                        else -> context.getString(R.string.open_app)
                    }
                    views.setTextViewText(R.id.condition_text, errorMsg)
                    views.setTextViewText(R.id.weather_icon_text, "❌")
                    views.setTextViewText(R.id.temperature_text, context.getString(R.string.widget_empty_temp))
                    views.setTextViewText(R.id.feels_like_text, "")
                    views.setTextViewText(R.id.min_temp_text, context.getString(R.string.widget_empty_min))
                    views.setTextViewText(R.id.max_temp_text, context.getString(R.string.widget_empty_max))
                    views.setTextViewText(R.id.forecast_day1_text, "")
                    views.setTextViewText(R.id.forecast_day2_text, "")
                    views.setTextViewText(R.id.forecast_day3_text, "")
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun applyFreshWeather(
            context: Context,
            views: RemoteViews,
            weatherData: WeatherResponse,
            cityName: String
        ) {
            val cachedWeather = WeatherCache.saveWeather(context, weatherData, cityName)
            applyCachedWeather(context, views, cachedWeather)
        }

        private fun applyCachedWeather(
            context: Context,
            views: RemoteViews,
            cachedWeather: WeatherCache.CachedWeather
        ) {
            views.setTextViewText(R.id.location_text, cachedWeather.cityName)
            views.setTextViewText(R.id.temperature_text, context.getString(R.string.temp_format, cachedWeather.temperature))
            views.setTextViewText(R.id.weather_icon_text, WeatherFormat.emoji(cachedWeather.weatherCode))
            views.setTextViewText(R.id.feels_like_text, context.getString(R.string.feels_like_format, cachedWeather.feelsLike))
            views.setTextViewText(
                R.id.condition_text,
                WeatherFormat.description(context, cachedWeather.weatherCode)
            )

            val today = cachedWeather.today
            if (today != null) {
                views.setTextViewText(R.id.min_temp_text, context.getString(R.string.min_temp_format, today.minTemp.toInt()))
                views.setTextViewText(R.id.max_temp_text, context.getString(R.string.max_temp_format, today.maxTemp.toInt()))
            } else {
                views.setTextViewText(R.id.min_temp_text, context.getString(R.string.widget_empty_min))
                views.setTextViewText(R.id.max_temp_text, context.getString(R.string.widget_empty_max))
            }

            val forecastViews = intArrayOf(R.id.forecast_day1_text, R.id.forecast_day2_text, R.id.forecast_day3_text)
            forecastViews.forEachIndexed { i, viewId ->
                val day = cachedWeather.daily.getOrNull(i + 1)
                views.setTextViewText(viewId, if (day != null) formatForecastDay(day) else "")
            }
        }

        // The word joiner after "°/" keeps the temperature range from wrapping onto two lines.
        private fun formatForecastDay(day: DailyForecast): String {
            return "${WeatherFormat.shortDayName(day)}\n${WeatherFormat.emoji(day.weatherCode)}\n" +
                "${day.minTemp.toInt()}°/\u2060${day.maxTemp.toInt()}°"
        }

        private fun formatClockTime(context: Context, now: Date): String {
            val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) {
                "HH:mm"
            } else {
                "h:mm"
            }
            return SimpleDateFormat(pattern, Locale.getDefault()).format(now)
        }
    }
}
