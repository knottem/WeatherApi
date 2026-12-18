package com.example.weatherapi.api;

import com.example.weatherapi.exceptions.ApiDisabledException;
import com.example.weatherapi.ratelimits.SmhiRateLimiter;
import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.domain.weather.WeatherSmhi;
import com.example.weatherapi.exceptions.ApiConnectionException;
import com.example.weatherapi.exceptions.RateLimitExceededException;
import com.example.weatherapi.services.WeatherApiService;
import com.example.weatherapi.util.HttpUtil;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;


import java.net.URI;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.example.weatherapi.util.WeatherMapper.createBaseWeather;

/**
 * This class handles all the communication with the smhi api.<br>
 * It contains methods for fetching the weather from the smhi api and creating the Weather object for the location.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class SmhiApi {

    private final ObjectMapper mapper = JsonMapper.builder().build();
    private final WeatherApiService weatherApiService;
    private final SmhiRateLimiter rateLimiter;
    private boolean isTestMode = false;


    @Autowired
    public SmhiApi (WeatherApiService weatherApiService, SmhiRateLimiter rateLimiter) {
        this.weatherApiService = weatherApiService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Sets the test mode to true or false.
     * @param isTestMode true if we are in test mode, false otherwise
     */
    public void setTestMode(boolean isTestMode) {
        this.isTestMode = isTestMode;
    }

    /**
     * Creates the URI for fetching weather data from the smhi api.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @return the URI for the smhi api
     */
    private URI getUriSmhi(double lon, double lat) {
        return URI.create("https://opendata-download-metfcst.smhi.se/api/category/snow1g/version/1/geotype/point/lon/"
                + lon + "/lat/" + lat + "/data.json");
    }

    /**
     * Gets the weather from the smhi api asynchronously.
     * @param city the City object for the location
     * @return a CompletableFuture containing the Weather object for the location
     */
    @Async
    public CompletableFuture<Weather> fetchWeatherSmhiAsync(City city) {
        return CompletableFuture.completedFuture(getWeatherSmhi(city.getLon(), city.getLat(), city));
    }

    /**
     * Gets the weather from the smhi api. If the location is in the cache, the weather is returned from the cache.
     * If the location is not in the cache, the weather is fetched from the smhi api and added to the cache before being returned.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the Weather object for the location
     * @throws ApiConnectionException if the connection to the smhi api fails
     * @throws ApiDisabledException if the smhi api is disabled
     * @throws RateLimitExceededException if the rate limit is exceeded
     */
    public Weather getWeatherSmhi(double lon, double lat, City city) {
        // First cache check with validation of api status
        Weather weather = weatherApiService.fetchWeatherData("SMHI", city, true, false, false, true);
        if (weather != null) {
            return weather;
        }

        try {
            long startTime = System.nanoTime();
            rateLimiter.acquire();

            // Second cache check after rate limiter wait with no validation of api status
            weather = weatherApiService.fetchWeatherData("SMHI", city, true, false, false, false);
            if (weather != null) {
                return weather;
            }

            log.info("Fetching weather data from the SMHI API for city: {}", city.getName());
            WeatherSmhi weatherSmhi = fetchWeatherSmhi(lon, lat, city);
            weather = createBaseWeather(lon, lat, city, "SMHI");
            addWeatherDataSmhi(weather, weatherSmhi);
            weatherApiService.saveWeatherData("SMHI", weather, true, false, false);
            long endTime = System.nanoTime();
            log.debug("SMHI API call took {} ms for city: {}", (endTime - startTime) / 1000000, city.getName());
            return weather;
        } catch (InterruptedException e) {
            log.error("Rate limiter interrupted for SMHI API", e);
            Thread.currentThread().interrupt();
            throw new RuntimeException("Rate limiter interrupted", e);
        }
    }

    /**
     * Fetches the weather from the smhi api or from a test file, depending on the test mode.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the WeatherSmhi object for the location
     * @throws ApiConnectionException if the weather data could not be fetched or parsed
     */
    private WeatherSmhi fetchWeatherSmhi(double lon, double lat, City city) throws ApiConnectionException {
        try {
            if (isTestMode) {
                String cityName = city.getName().toLowerCase();
                log.info("Using test data for SMHI: {}", cityName);
                return mapper.readValue(getClass().getResourceAsStream("/weatherexamples/smhi/" +
                        mapper.readValue(getClass().getResourceAsStream("/weatherexamples/citiesexamples.json"), Map.class)
                                .get(cityName)), WeatherSmhi.class);
            } else {
                URI uri = getUriSmhi(lon, lat);
                HttpResponse<String> response = HttpUtil.getContentFromUrl(uri);

                if (response.statusCode() != 200) {
                    throw new ApiConnectionException("Error: Received status code " + response.statusCode());
                }

                return mapper.readValue(response.body(), WeatherSmhi.class);
            }
        } catch (Exception e) {
            log.error("Could not connect to SMHI API: {}", e.getMessage());
            throw new ApiConnectionException("Could not connect to SMHI API, please contact the site administrator");
        }
    }


    /**
     * Adds the weather data to the Weather object.
     * @param weather the Weather object for the location
     * @param weatherSmhi the WeatherSmhi object for the location
     */
    private void addWeatherDataSmhi(Weather weather, WeatherSmhi weatherSmhi) {
        weatherSmhi.timeSeries().forEach(t -> {
            WeatherSmhi.Data d = t.data();

            weather.addWeatherData(
                    t.time(),
                    valueOrDefault(d.air_temperature()),
                    intValueOrDefault(d.symbol_code()),
                    valueOrDefault(d.wind_speed()),
                    valueOrDefault(d.wind_from_direction()),
                    valueOrDefault(d.relative_humidity()),
                    (valueOrDefault(d.precipitation_amount_min()) + valueOrDefault(d.precipitation_amount_max())) / 2
            );
        });
    }

    /**
     * Checks if the value is null.
     * @param value the value to check
     * @return 0.0 if the value is null, otherwise the original value
     */
    private float valueOrDefault(Float value) {
        return value != null ? value : (float) 0.0;
    }

    /**
     * Checks if the value is null.
     * @param value the value to check
     * @return 0 if the value is null, otherwise the original value
     */
    private int intValueOrDefault(Integer value) {
        return value != null ? value : 0;
    }
}