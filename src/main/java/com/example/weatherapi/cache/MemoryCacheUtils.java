package com.example.weatherapi.cache;

import com.example.weatherapi.domain.weather.Weather;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.example.weatherapi.util.WeatherValidation.isWeatherValid;

/**
 * This class handles the caching of weather data in memory using Caffeine.<br>
 * It contains methods for fetching, adding and removing weather data from the cache.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Service
public class MemoryCacheUtils {

    private final Logger log;
    private final CaffeineCache cache;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Value("${cache.time.in.minutes}")
    private int cacheTimeInMinutes;

    @Autowired
    public MemoryCacheUtils(CacheManager cacheManager) {
        this.log = LoggerFactory.getLogger(MemoryCacheUtils.class);
        this.cache = (CaffeineCache) Objects.requireNonNull(cacheManager.getCache("cache"));
    }

    /**
     * Gets the weather data from the memory cache using the specified cache key.
     * @param key the cache key for the weather data
     * @param cityName the name of the city used for logging
     * @param smhi true if the smhi api is enabled, false otherwise
     * @param yr true if the yr api is enabled, false otherwise
     * @param fmi true if the fmi api is enabled, false otherwise
     * @return the Weather object for the city or null if the weather data is missing or has expired
     */
    public Weather getWeatherFromCache(String key, String cityName, boolean smhi, boolean yr, boolean fmi){
        List<String> enabledApis = new ArrayList<>();
        if (smhi) enabledApis.add("SMHI");
        if (yr) enabledApis.add("YR");
        if (fmi) enabledApis.add("FMI");
        return getWeatherFromCache(key, cityName, enabledApis);
    }

    /**
     * Gets the weather data from the memory cache using the specified cache key.
     * @param key the cache key for the weather data
     * @param cityName the name of the city used for logging
     * @param enabledApis a list of the enabled apis used for logging
     * @return the Weather object for the city or null if the weather data is missing or has expired
     */
    public Weather getWeatherFromCache(String key, String cityName, List<String> enabledApis) {
        Weather weatherFromCache = cache.get(key, Weather.class);

        if (weatherFromCache == null) {
            return null;
        }

        if (!isWeatherValid(weatherFromCache.getTimestamp(), cacheTimeInMinutes)) {
            evictCacheIfPresent(key, cityName);
            return null;
        }

        if (enabledApis != null && !enabledApis.isEmpty()) {
            log.info("Cache hit for City: {} with APIs: {} Timestamp: {}", cityName, enabledApis, weatherFromCache.getTimestamp().truncatedTo(ChronoUnit.SECONDS));
        } else {
            log.info("Cache hit for City: {} with All APIs Timestamp: {}", cityName, weatherFromCache.getTimestamp().truncatedTo(ChronoUnit.SECONDS));
        }

        return weatherFromCache;
    }

    /**
     * Adds a copy of the Weather object to the memory cache using the specified cache key.
     * @param key the cache key for the weather data
     * @param weather the Weather object to cache
     */
    public void putWeatherInCache(String key, Weather weather) {
        cache.put(key, objectMapper.convertValue(weather, Weather.class));
    }

    /**
     * Removes the weather data from the memory cache if the specified cache key exists.
     * @param key the cache key for the weather data
     * @param cityName the name of the city used for logging
     */
    public void evictCacheIfPresent(String key, String cityName) {
        if (cache.getNativeCache().asMap().containsKey(key)) {
            log.info("Evicting cache for city: {}, key: {}", cityName, key);
            cache.evict(key);
        }
    }

}
