package com.example.weatherapi.cache;

import com.example.weatherapi.domain.entities.LatestWeatherApiEntity;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.repositories.LatestWeatherApiRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static com.example.weatherapi.util.SunriseUtil.getSunriseSunset;
import static com.example.weatherapi.util.WeatherMapper.convertToWeather;

/**
 * This class handles the preloading of weather data into the memory cache when the application starts.<br>
 * Only weather data that has not expired is fetched from the database and added to the memory cache.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Service
public class WeatherCachePreload {

    private final Logger log;
    private final LatestWeatherApiRepository latestWeatherApiRepository;
    private final MemoryCacheUtils memoryCacheUtils;
    private final int cacheTimeInMinutes;

    @Autowired
    public WeatherCachePreload(LatestWeatherApiRepository latestWeatherApiRepository,
                               MemoryCacheUtils memoryCacheUtils,
                               @Value("${cache.time.in.minutes}") int cacheTimeInMinute) {
        this.latestWeatherApiRepository = latestWeatherApiRepository;
        this.memoryCacheUtils = memoryCacheUtils;
        this.cacheTimeInMinutes = cacheTimeInMinute;
        this.log = LoggerFactory.getLogger(WeatherCachePreload.class);
    }

    /**
     * Preloads valid weather data from the database into the memory cache when the application starts.<br>
     * The sunrise and sunset times are calculated before the weather data is added to the cache.
     * @throws IllegalArgumentException if a weather entry has no apis specified
     */
    @PostConstruct
    public void preloadValidWeatherData() {
        ZonedDateTime validThreshold = ZonedDateTime.now(ZoneId.of("UTC")).minusMinutes(cacheTimeInMinutes);

        List<LatestWeatherApiEntity> validWeatherData = latestWeatherApiRepository.findValidWeatherData(validThreshold);
        log.info("Preloading {} valid weather entries into memory cache", validWeatherData.size());

        for (LatestWeatherApiEntity entry : validWeatherData) {
            Weather weather = convertToWeather(entry.getLatestWeather(), entry);
            getSunriseSunset(weather);
            String cacheKey = determineCacheKey(entry);
            log.info("Preloading weather data for city: {} with cache key: {}", entry.getCity().getName(), cacheKey);
            memoryCacheUtils.putWeatherInCache(cacheKey, weather);
        }

    }

    /**
     * Determines the cache key based on the city name and the combination of apis used.<br>
     * The city name is converted to lowercase and the api names are sorted alphabetically and separated by underscores.<br>
     * If all three apis are used, merged is appended to the city name instead.
     * <p>
     * Examples:
     * <ul>
     *     <li>stockholmSMHI</li>
     *     <li>stockholmFMI_YR</li>
     *     <li>stockholmmerged</li>
     * </ul>
     * @param entry the LatestWeatherApiEntity containing the city and the apis used
     * @return the cache key for the weather data
     * @throws IllegalArgumentException if no apis are specified
     */
    public String determineCacheKey(LatestWeatherApiEntity entry) {
        String cityName = entry.getCity().getName().toLowerCase();

        List<String> apis = new ArrayList<>();
        if (entry.isSmhi()) apis.add("SMHI");
        if (entry.isYr()) apis.add("YR");
        if (entry.isFmi()) apis.add("FMI");

        apis = apis.stream().sorted().toList();

        if (apis.size() == 3) {
            return cityName + "merged";
        } else if (!apis.isEmpty()) {
            return cityName + String.join("_", apis);
        }

        throw new IllegalArgumentException("Invalid API combination for city: " + cityName);
    }

}