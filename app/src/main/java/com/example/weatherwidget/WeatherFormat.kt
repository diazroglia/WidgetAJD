package com.example.weatherwidget

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Presentation helpers shared by the widget and the forecast screen. */
object WeatherFormat {

    private val SHORT_DAY_NAMES = arrayOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

    // Own table: the platform's Spanish abbreviations vary by device ("dic." vs "dic").
    private val SHORT_MONTH_NAMES = arrayOf(
        "ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"
    )

    fun shortDayName(day: DailyForecast): String {
        return SHORT_DAY_NAMES[LocalDate.parse(day.date).dayOfWeek.value - 1]
    }

    /** "17 dic" */
    fun shortDate(day: DailyForecast): String {
        val date = LocalDate.parse(day.date)
        return "${date.dayOfMonth} ${SHORT_MONTH_NAMES[date.monthValue - 1]}"
    }

    /** "HH:mm" (or "h:mm" in 12h mode) in the device time zone, or null if missing. */
    fun localTime(context: Context, isoInstant: String?): String? {
        if (isoInstant == null) return null
        return try {
            Instant.parse(isoInstant).atZone(ZoneId.systemDefault()).format(timeFormatter(context))
        } catch (e: Exception) {
            null
        }
    }

    fun localTime(context: Context, epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(timeFormatter(context))
    }

    fun windKmh(metersPerSecond: Double): Int = Math.round(metersPerSecond * 3.6).toInt()

    private fun timeFormatter(context: Context): DateTimeFormatter {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        return DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
    }

    fun description(context: Context, code: Int): String {
        return when (code) {
            1000 -> context.getString(R.string.weather_clear_sky)
            1100 -> context.getString(R.string.weather_mostly_clear)
            1101 -> context.getString(R.string.weather_partly_cloudy)
            1102 -> context.getString(R.string.weather_mostly_cloudy)
            1001 -> context.getString(R.string.weather_cloudy)
            2000, 2100 -> context.getString(R.string.weather_fog)
            4000 -> context.getString(R.string.weather_drizzle)
            4001, 4200 -> context.getString(R.string.weather_rain)
            4201 -> context.getString(R.string.weather_heavy_rain)
            5000, 5001, 5100 -> context.getString(R.string.weather_snow)
            5101 -> context.getString(R.string.weather_heavy_snow)
            6000, 6001, 6200, 6201 -> context.getString(R.string.weather_freezing_rain)
            7000, 7101, 7102 -> context.getString(R.string.weather_hail)
            8000 -> context.getString(R.string.weather_thunderstorm)
            else -> context.getString(R.string.weather_unknown)
        }
    }

    fun emoji(code: Int): String {
        return when (code) {
            1000 -> "☀️"
            1100 -> "🌤️"
            1101 -> "⛅"
            1102 -> "🌥️"
            1001 -> "☁️"
            2000, 2100 -> "🌫️"
            4000 -> "🌧️"
            4001, 4200 -> "🌧️"
            4201 -> "⛈️"
            5000, 5001, 5100 -> "❄️"
            5101 -> "❄️"
            6000, 6001, 6200, 6201 -> "🌨️"
            7000, 7101, 7102 -> "🌨️"
            8000 -> "⛈️"
            else -> "🌡️"
        }
    }
}
