package com.example.weatherapi.cache;

import com.example.weatherapi.domain.entities.CityEntity;
import com.example.weatherapi.domain.entities.LatestWeatherApiEntity;
import com.example.weatherapi.domain.entities.WeatherEntity;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.exceptions.CityNotFoundException;
import com.example.weatherapi.queue.WeatherSaveQueue;
import com.example.weatherapi.repositories.CityRepository;
import com.example.weatherapi.repositories.LatestWeatherApiRepository;
import com.example.weatherapi.repositories.WeatherEntityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.example.weatherapi.util.WeatherMapper.*;
import static com.example.weatherapi.util.WeatherValidation.isWeatherValid;

/**
 * This class handles the caching of weather data in the database.<br>
 * It contains methods for fetching and saving weather data based on the city and the combination of apis used.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Service
public class CacheDB {

    private final Logger LOG;
    private final WeatherEntityRepository weatherEntityRepository;
    private final LatestWeatherApiRepository latestWeatherApiRepository;
    private final CityRepository cityRepository;
    private final WeatherSaveQueue weatherSaveQueue;

    @Value("${cache.time.in.minutes}")
    private int cacheTimeInMinutes;

    @Autowired
    private CacheDB(WeatherEntityRepository weatherEntityRepository,
                    LatestWeatherApiRepository latestWeatherApiRepository,
                    CityRepository cityRepository,
                    WeatherSaveQueue weatherSaveQueue) {
        LOG = LoggerFactory.getLogger(CacheDB.class);
        this.weatherEntityRepository = weatherEntityRepository;
        this.cityRepository = cityRepository;
        this.latestWeatherApiRepository = latestWeatherApiRepository;
        this.weatherSaveQueue = weatherSaveQueue;

    }

    public CacheDB() {
        LOG = LoggerFactory.getLogger(CacheDB.class);
        this.weatherEntityRepository = null;
        this.cityRepository = null;
        this.latestWeatherApiRepository = null;
        this.weatherSaveQueue = null;
    }

    /**
     * Gets the latest weather data from the database cache for the specified city and combination of apis.<br>
     * The weather data is checked against the configured cache time before being returned.
     * @param cityName the name of the city
     * @param smhi true if the smhi api is used, false otherwise
     * @param yr true if the yr api is used, false otherwise
     * @param fmi true if the fmi api is used, false otherwise
     * @return the Weather object for the city or null if the weather data is missing or has expired
     * @throws RuntimeException if the city is not found in the database
     */
    @Transactional
    public Weather getWeatherFromCache(String cityName, boolean smhi, boolean yr, boolean fmi) {
        if (cacheTimeInMinutes < 0) {
            LOG.warn("Cache time in minutes is negative, setting it to default value of 60 minutes");
            cacheTimeInMinutes = 60;
        }

        CityEntity cityEntity = cityRepository.findByNameIgnoreCase(cityName)
                .orElseThrow(() -> new RuntimeException("City not found: " + cityName));

        Optional<LatestWeatherApiEntity> latestApiOptional = latestWeatherApiRepository
                .findByCityAndSmhiAndYrAndFmi(cityEntity, smhi, yr, fmi);

        String apisUsed = formatApisUsed(smhi, yr, fmi);

        if (latestApiOptional.isEmpty()) {
            LOG.debug("Database cache doesn't exist for city: {} with APIs: {} in the database", cityName, apisUsed);
            return null;
        }

        WeatherEntity cachedWeather = latestApiOptional.get().getLatestWeather();

        if (cachedWeather == null) {
            LOG.debug("Database cache found for city: {} with APIs: {}, but no associated weather data.",
                    cityName,
                    apisUsed
            );
            return null;
        }

        if (!isWeatherValid(cachedWeather.getTimeStamp(), cacheTimeInMinutes)) {
            LOG.debug("Database cache expired for city: {} with APIs: {} in the database", cityName, apisUsed);
            return null;
        }

        LOG.info("Database cache hit for city: {} with APIs: {} in the database", cityName, apisUsed);
        return convertToWeather(cachedWeather, latestApiOptional.get());

    }

    /**
     * Adds a task to the weather save queue to save the weather data to the database.
     * @param weather the Weather object to save
     * @param successfulApis a list of the apis that successfully returned weather data
     * @throws IllegalStateException if the weather save queue has been shut down
     */
    public void saveDB(Weather weather, List<String> successfulApis) {
        boolean smhi = successfulApis.contains("SMHI");
        boolean yr = successfulApis.contains("YR");
        boolean fmi = successfulApis.contains("FMI");
        weatherSaveQueue.addTask(() -> save(weather, smhi, yr, fmi));
    }

    /**
     * Adds a task to the weather save queue to save the weather data to the database.
     * @param weather the Weather object to save
     * @param smhi true if the smhi api was used, false otherwise
     * @param yr true if the yr api was used, false otherwise
     * @param fmi true if the fmi api was used, false otherwise
     * @throws IllegalStateException if the weather save queue has been shut down
     */
    public void saveDB(Weather weather, boolean smhi, boolean yr, boolean fmi) {
        weatherSaveQueue.addTask(() -> save(weather, smhi, yr, fmi));
    }

    /**
     * Saves the weather data to the database.<br>
     * Creates or updates the reference to the latest weather data for the city and combination of apis used.
     * @param weather the Weather object to save
     * @param smhi true if the smhi api was used, false otherwise
     * @param yr true if the yr api was used, false otherwise
     * @param fmi true if the fmi api was used, false otherwise
     * @throws CityNotFoundException if the city is not found in the database
     */
    private void save(Weather weather, boolean smhi, boolean yr, boolean fmi) {
        long start = System.nanoTime();
        CityEntity cityEntity = cityRepository.findByNameIgnoreCase(weather.getCity().getName())
                .orElseThrow(() -> new CityNotFoundException("City not found: " + weather.getCity().getName()));

        WeatherEntity weatherEntity = weatherEntityRepository.save(convertToWeatherEntity(weather, cityEntity));

        LatestWeatherApiEntity latestWeatherApi = latestWeatherApiRepository
                .findByCityAndSmhiAndYrAndFmi(cityEntity, smhi, yr, fmi)
                .orElse(null);

        if (latestWeatherApi == null) {
            latestWeatherApi = new LatestWeatherApiEntity();
            latestWeatherApi.setCity(cityEntity);
            latestWeatherApi.setSmhi(smhi);
            latestWeatherApi.setYr(yr);
            latestWeatherApi.setFmi(fmi);
        }

        latestWeatherApi.setLatestWeather(weatherEntity);
        latestWeatherApiRepository.save(latestWeatherApi);

        LOG.debug("Saved weather data to database with city: {}, and APIs: {} ", cityEntity.getName(), formatApisUsed(smhi, yr, fmi));
        LOG.debug("Time taken to save weather data to database: {} ms", (System.nanoTime() - start) / 1000000);
    }

    /**
     * Formats the names of the apis used into a comma separated string.
     * @param smhi true if the smhi api was used, false otherwise
     * @param yr true if the yr api was used, false otherwise
     * @param fmi true if the fmi api was used, false otherwise
     * @return a string containing the names of the apis used
     */
    private String formatApisUsed(boolean smhi, boolean yr, boolean fmi) {
        List<String> apis = new ArrayList<>();
        if (smhi) apis.add("SMHI");
        if (yr) apis.add("YR");
        if (fmi) apis.add("FMI");
        return String.join(", ", apis);
    }

}
