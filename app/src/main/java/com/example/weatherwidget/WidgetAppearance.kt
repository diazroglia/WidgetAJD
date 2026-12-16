package com.example.weatherwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews

/** User-adjustable look of the widget: for now, how transparent its background is. */
object WidgetAppearance {
    private const val PREFS_NAME = "weather_prefs"
    private const val KEY_TRANSPARENCY = "background_transparency"
    private const val DEFAULT_TRANSPARENCY = 45 // percent; close to the original glass look

    fun getTransparency(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TRANSPARENCY, DEFAULT_TRANSPARENCY)

    fun setTransparency(context: Context, percent: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_TRANSPARENCY, percent.coerceIn(0, 100)).apply()
    }

    fun applyTo(context: Context, views: RemoteViews) {
        val alpha = Math.round(255 * (100 - getTransparency(context)) / 100f)
        views.setInt(R.id.widget_background, "setImageAlpha", alpha)
    }

    /** Repaints only the background of every placed widget; no network or location. */
    fun applyToAllWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidget::class.java))
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_weather)
        applyTo(context, views)
        manager.partiallyUpdateAppWidget(ids, views)
    }
}
