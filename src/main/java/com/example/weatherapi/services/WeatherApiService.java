package com.example.weatherapi.services;

import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.exceptions.ApiDisabledException;

/**
 * Service interface for managing weather data from individual weather apis.<br>
 * Contains methods for retrieving cached weather data, validating api statuses
 * and saving weather data to the memory cache and database.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public interface WeatherApiService {

    /**
     * Gets the weather data for the specified city and weather api from the memory cache.<br>
     * If no valid cached weather data is found and api status validation is enabled,
     * the status of the specified api is checked before returning null.
     * <p>
     * Cached weather data is returned without validating the api status.
     * @param apiName the name of the weather api
     * @param city the City object for the location
     * @param smhiFlag true if the smhi api is used, false otherwise
     * @param yrFlag true if the yr api is used, false otherwise
     * @param fmiFlag true if the fmi api is used, false otherwise
     * @param validateApiStatus true if the api status should be validated, false otherwise
     * @return the Weather object for the location or null if no valid cached weather data is found
     * @throws ApiDisabledException if validation is enabled and the api is disabled or its status is missing
     */
    Weather fetchWeatherData(String apiName, City city, boolean smhiFlag, boolean yrFlag, boolean fmiFlag, boolean validateApiStatus);

    /**
     * Adds the weather data to the database save queue and stores a copy in the memory cache.<br>
     * The sunrise and sunset times are calculated before the weather data is added to the memory cache.
     * @param apiName the name of the weather api
     * @param weather the Weather object to save
     * @param smhiFlag true if the smhi api was used, false otherwise
     * @param yrFlag true if the yr api was used, false otherwise
     * @param fmiFlag true if the fmi api was used, false otherwise
     * @throws IllegalStateException if the weather save queue has been shut down
     */
    void saveWeatherData(String apiName, Weather weather, boolean smhiFlag, boolean yrFlag, boolean fmiFlag);

}
