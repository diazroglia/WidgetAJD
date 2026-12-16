package com.example.weatherwidget

import retrofit2.Retrofit
import java.time.OffsetDateTime
import java.time.ZoneId
import retrofit2.converter.gson.GsonConverterFactory

object WeatherRepository {
    private const val BASE_URL = "https://api.tomorrow.io/"
    private val API_KEY = BuildConfig.TOMORROW_API_KEY

    private val api: WeatherApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(WeatherApi::class.java)
    }

    suspend fun getCurrentWeather(lat: Double, lon: Double): WeatherResponse {
        val location = "$lat,$lon"
        val tomorrowResponse = api.getWeather(
            location = location,
            apikey = API_KEY,
            fields = "temperature,temperatureApparent,weatherCode,temperatureMax,temperatureMin,windSpeed,humidity," +
                "precipitationProbabilityMax,windSpeedMax,sunriseTime,sunsetTime",
            timesteps = "current,1d"
        )

        // Parse timelines. We must find them by timestep.
        val currentTimeline = tomorrowResponse.data.timelines.find { it.timestep == "current" }
        val dailyTimeline = tomorrowResponse.data.timelines.find { it.timestep == "1d" }

        val currentValues = currentTimeline?.intervals?.firstOrNull()?.values
        val dailyIntervals = dailyTimeline?.intervals ?: emptyList()

        val temp = currentValues?.temperature ?: 0.0
        val windSpeed = currentValues?.windSpeed ?: 0.0 // in m/s (metric default)
        val humidity = currentValues?.humidity ?: 0.0 // in %

        // Water vapor pressure (e) in hPa
        val e = (humidity / 100.0) * 6.105 * Math.exp((17.27 * temp) / (237.7 + temp))
        // Apparent temperature formula (Australian Bureau of Meteorology - BOM)
        val apparentTemp = temp + 0.33 * e - 0.70 * windSpeed - 4.0

        val current = Current(
            temperature = temp,
            weatherCode = currentValues?.weatherCode ?: 0,
            apparentTemperature = apparentTemp,
            windSpeed = windSpeed,
            humidity = humidity,
            time = currentTimeline?.intervals?.firstOrNull()?.startTime
        )

        // Daily intervals start at 06:00 local time (as a UTC instant), so the local
        // date of the start is the day the forecast is for.
        val daily = dailyIntervals.map { interval ->
            DailyForecast(
                date = OffsetDateTime.parse(interval.startTime)
                    .atZoneSameInstant(ZoneId.systemDefault())
                    .toLocalDate()
                    .toString(),
                minTemp = interval.values.temperatureMin ?: 0.0,
                maxTemp = interval.values.temperatureMax ?: 0.0,
                weatherCode = interval.values.weatherCode ?: 0,
                precipitationProbability = interval.values.precipitationProbabilityMax?.toInt() ?: 0,
                windSpeedMax = interval.values.windSpeedMax ?: 0.0,
                sunriseTime = interval.values.sunriseTime,
                sunsetTime = interval.values.sunsetTime
            )
        }

        return WeatherResponse(current = current, daily = daily)
    }
}
