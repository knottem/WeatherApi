package com.example.weatherapi.api;

import com.example.weatherapi.exceptions.ApiDisabledException;
import com.example.weatherapi.ratelimits.YrRateLimiter;
import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.domain.weather.WeatherYr;
import com.example.weatherapi.exceptions.ApiConnectionException;
import com.example.weatherapi.exceptions.RateLimitExceededException;
import com.example.weatherapi.services.WeatherApiService;
import com.example.weatherapi.util.HttpUtil;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.example.weatherapi.util.WeatherCodeMapper.mapToWeatherCodeYR;
import static com.example.weatherapi.util.WeatherMapper.createBaseWeather;

/**
 * This class handles all the communication with the yr api.<br>
 * It contains methods for fetching the weather from the yr api and creating the Weather object for the location.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class YrApi {

    private final ObjectMapper mapper = JsonMapper.builder().build();
    private final WeatherApiService weatherApiService;
    private final YrRateLimiter rateLimiter;

    // Gets the domain and contact info from the application.properties file, contact info is required by the YR API
    @Value("${your.domain}")
    private String domain = "localhost";
    @Value("${contact.github}")
    private String contact;
    private boolean isTestMode = false;

    @Autowired
    public YrApi (WeatherApiService weatherApiService, YrRateLimiter rateLimiter) {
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
     * Creates the URI for fetching weather data from the yr api.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @return the URI for the yr api
     */
    private URI getUriYr(double lon, double lat) {
        return URI.create("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat="
                + lat + "&lon=" + lon);
    }

    /**
     * Gets the weather from the yr api asynchronously.
     * @param city the City object for the location
     * @return a CompletableFuture containing the Weather object for the location
     */
    @Async
    public CompletableFuture<Weather> fetchWeatherYrAsync(City city) {
        return CompletableFuture.completedFuture(getWeatherYr(city.getLon(), city.getLat(), city));
    }

    /**
     * Gets the weather from the yr api. If the location is in the cache, the weather is returned from the cache.<br>
     * If the location is not in the cache, the weather is fetched from the yr api and added to the cache before being returned.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the Weather object for the location
     * @throws ApiConnectionException if the connection to the yr api fails
     * @throws ApiDisabledException if the yr api is disabled
     * @throws RateLimitExceededException if the rate limit is exceeded
     */
    public Weather getWeatherYr(double lon, double lat, City city) {
        // First cache check with validation of api status
        Weather weather = weatherApiService.fetchWeatherData("YR", city, false, true, false, true);
        if(weather != null) {
            return weather;
        }

        try {
            long startTime = System.nanoTime();
            rateLimiter.acquire();

            // Second cache check after rate limiter wait with no validation of api status
            weather = weatherApiService.fetchWeatherData("YR", city, false, true, false, false);
            if (weather != null) {
                return weather;
            }
            log.info("Fetching weather data from the YR API...");
            WeatherYr weatherYr = fetchWeatherYr(lon, lat, city);
            weather = createBaseWeather(lon, lat, city, "YR");
            addWeatherDataYr(weather, weatherYr);
            weatherApiService.saveWeatherData("YR", weather, false, true, false);
            long endTime = System.nanoTime();
            log.debug("YR API call took {} ms", (endTime - startTime) / 1000000);
            return weather;
        } catch (InterruptedException e) {
            log.error("Rate limiter interrupted for YR API", e);
            Thread.currentThread().interrupt();
            throw new RuntimeException("Rate limiter interrupted", e);
        }
    }

    /**
     * Fetches the weather from the yr api or from a test file, depending on the test mode.<br>
     * The yr api requires a custom User-Agent header, otherwise it will return 403 Forbidden.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the WeatherYr object for the location
     * @throws ApiConnectionException if the weather data could not be fetched or parsed
     */
    private WeatherYr fetchWeatherYr(double lon, double lat, City city) {
        try {
            if (isTestMode) {
                return mapper.readValue(getClass().getResourceAsStream("/weatherexamples/yr/" +
                                mapper.readValue(getClass().getResourceAsStream("/weatherexamples/citiesexamples.json"), Map.class).get(city.getName().toLowerCase())),
                        WeatherYr.class);
            } else {
                URI uri = getUriYr(lon, lat);
                Map<String, String> headers = Map.of(
                        "User-Agent", domain,
                        "sitename", contact
                );
                HttpResponse<String> response = HttpUtil.getContentFromUrl(uri, headers);

                if (response.statusCode() == 403) {
                    throw new ApiConnectionException("Forbidden: Custom User-Agent is required.");
                }

                if (response.statusCode() != 200) {
                    throw new ApiConnectionException("Could not connect to YR API, please contact the site administrator");
                }

                return mapper.readValue(response.body(), WeatherYr.class);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiConnectionException("Request to YR API was interrupted");
        } catch (Exception e) {
            log.warn("Could not connect to YR API", e);
            throw new ApiConnectionException("Could not connect to YR API, please contact the site administrator");
        }
    }

    /**
     * Adds the weather data to the Weather object.
     * @param weather the Weather object for the location
     * @param weatherYr the WeatherYr object for the location
     */
    private void addWeatherDataYr(Weather weather, WeatherYr weatherYr) {
        weatherYr.properties().timeseries().forEach(t -> weather.addWeatherData(t.time(),
                    t.data().instant().details().air_temperature(),
                    mapToWeatherCodeYR(t),
                    t.data().instant().details().wind_speed(),
                    t.data().instant().details().wind_from_direction(),
                    t.data().instant().details().relative_humidity(),
                getPrecipitationAmount(t)));
    }

    /**
     * Gets the precipitation amount for the next hour.<br>
     * If the precipitation amount for the next hour is unavailable, the next 6 or 12 hours are checked instead.
     * @param t the time series containing the weather data
     * @return the precipitation amount or -99 if no precipitation data is available
     */
    private float getPrecipitationAmount(WeatherYr.TimeSeries t) {
        if (t.data().next_1_hours() != null && t.data().next_1_hours().details() != null
                && t.data().next_1_hours().details().precipitation_amount() != null) {
            return t.data().next_1_hours().details().precipitation_amount();
        } else if (t.data().next_6_hours() != null && t.data().next_6_hours().details() != null
                && t.data().next_6_hours().details().precipitation_amount() != null) {
            return t.data().next_6_hours().details().precipitation_amount();
        } else if (t.data().next_12_hours() != null && t.data().next_12_hours().details() != null
                && t.data().next_12_hours().details().precipitation_amount() != null) {
            return t.data().next_12_hours().details().precipitation_amount();
        } else {
            return -99.0f;
        }
    }

}
