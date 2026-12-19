package com.example.weatherapi.services.impl;

import com.example.weatherapi.cache.ApiStatusCache;
import com.example.weatherapi.cache.CacheDB;
import com.example.weatherapi.cache.MemoryCacheUtils;
import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.entities.ApiStatus;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.exceptions.ApiDisabledException;
import com.example.weatherapi.services.WeatherApiService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static com.example.weatherapi.util.SunriseUtil.getSunriseSunset;

/**
 * Implementation of WeatherApiService responsible for managing cached weather data
 * from individual weather apis.<br>
 * Handles api status validation, memory caching and asynchronous database saves.
 *
 * @author Erik Wallenius
 * @see WeatherApiService
 * @see ApiStatusCache
 * @see MemoryCacheUtils
 * @see CacheDB
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Service
public class WeatherApiServiceImpl implements WeatherApiService {

    private final ApiStatusCache apiStatusCache;
    private final MemoryCacheUtils memoryCacheUtils;
    private final CacheDB cacheDB;
    private final ObjectMapper objectMapper;

    @Autowired
    public WeatherApiServiceImpl(
            ApiStatusCache apiStatusCache,
            MemoryCacheUtils memoryCacheUtils,
            CacheDB cacheDB) {
        this.apiStatusCache = apiStatusCache;
        this.memoryCacheUtils = memoryCacheUtils;
        this.cacheDB = cacheDB;
        this.objectMapper = JsonMapper.builder().build();
    }

    @Override
    public Weather fetchWeatherData(String apiName, City city, boolean smhiFlag, boolean yrFlag, boolean fmiFlag, boolean validateApiStatus) {
        String apiUpper = apiName.toUpperCase();
        String key = getKey(city, apiUpper);

        Weather weatherFromCache = memoryCacheUtils.getWeatherFromCache(key, city.getName(), smhiFlag, yrFlag, fmiFlag);
        if (weatherFromCache != null) {
            return weatherFromCache;
        }

        if (validateApiStatus) {
            ApiStatus apiStatus = apiStatusCache.getApiStatus(apiUpper);
            if (apiStatus == null || !apiStatus.isActive()) {
                log.warn("{} API is currently inactive", apiUpper);
                throw new ApiDisabledException(apiUpper + " API is currently inactive");
            }
        }

        return null;
    }

    @Override
    public void saveWeatherData(String apiName, Weather weather, boolean smhiFlag, boolean yrFlag, boolean fmiFlag) {
        String key = getKey(weather.getCity(), apiName);
        cacheDB.saveDB(weather, smhiFlag, yrFlag, fmiFlag);
        getSunriseSunset(weather);
        memoryCacheUtils.putWeatherInCache(key, objectMapper.convertValue(weather, Weather.class));
    }

    /**
     * Generates a cache key by combining the lowercase city name with the uppercase api name.
     * <p>
     * Example: stockholmSMHI
     * @param city the City object for the location
     * @param apiName the name of the weather api
     * @return the cache key for the weather data
     */
    private String getKey(City city, String apiName) {
        return city.getName().toLowerCase() + apiName.toUpperCase();
    }

}
