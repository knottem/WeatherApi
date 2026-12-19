package com.example.weatherapi.services;

import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.exceptions.*;
import org.springframework.http.ResponseEntity;

import java.util.List;

/**
 * Service interface for retrieving weather forecasts for a specified city.<br>
 * Weather data can be retrieved from all enabled weather apis or from a custom
 * selection of weather apis and merged into a single Weather object.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public interface WeatherService {

    /**
     * Gets the merged weather forecast for the specified city using all enabled weather apis.<br>
     * If valid cached weather data is available, it is returned from the memory cache.
     * Otherwise, weather data is fetched from the enabled apis and merged into a single Weather object.
     * <p>
     * If one or more apis fail, the weather data from the successful apis is used.
     * @param city the name of the city
     * @return a ResponseEntity containing the merged Weather object
     * @throws CityNotFoundException if the city is not found in the database
     * @throws ApiDisabledException if all weather apis are disabled
     * @throws RateLimitExceededException if the only enabled api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all enabled apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     * @throws InvalidApiUsageException if an unsupported api or an invalid combination of apis is requested
     */
    ResponseEntity<Weather> fetchWeatherMergedResponse(String city);

    /**
     * Gets the weather forecast for the specified city using the selected weather apis.<br>
     * The requested apis are validated before retrieving the weather data.
     * If multiple apis are selected, the weather data is merged into a single Weather object.
     * <p>
     * If no apis are specified, all enabled apis are used.
     * The fmi api cannot be requested on its own.
     * <p>
     * If one or more apis fail, the weather data from the successful apis is used.
     * @param city the name of the city
     * @param apis a list containing the names of the weather apis to use
     * @return a ResponseEntity containing the Weather object for the specified city
     * @throws CityNotFoundException if the city is not found in the database
     * @throws InvalidApiUsageException if an unsupported api or an invalid combination of apis is requested
     * @throws ApiDisabledException if a requested api is disabled or all weather apis are disabled
     * @throws ApiConnectionException if a request to an individual weather api fails
     * @throws RateLimitExceededException if an individually requested api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all requested apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     * @see #fetchWeatherMergedResponse(String)
     */
    ResponseEntity<Weather> fetchWeatherMergedCustomApisResponse(String city, List<String> apis);

}