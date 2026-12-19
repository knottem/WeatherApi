package com.example.weatherapi.repositories;

import com.example.weatherapi.cache.WeatherCachePreload;
import com.example.weatherapi.domain.entities.CityEntity;
import com.example.weatherapi.domain.entities.LatestWeatherApiEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for managing references to the latest weather data
 * for each city and combination of weather apis.
 *
 * @author Erik Wallenius
 * @see LatestWeatherApiEntity
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public interface LatestWeatherApiRepository extends JpaRepository<LatestWeatherApiEntity, UUID> {

    Optional<LatestWeatherApiEntity> findByCityAndSmhiAndYrAndFmi(CityEntity city, boolean smhi, boolean yr, boolean fmi);

    /**
     * Fetches the latest weather entries with a timestamp newer than the specified threshold.<br>
     * The associated weather data is fetched in the same query to avoid additional database calls.
     * <p>
     * Used to preload valid weather data into the memory cache when the application starts.
     * @see WeatherCachePreload#preloadValidWeatherData()
     * @param validThreshold the timestamp after which weather data is considered valid
     * @return a list of LatestWeatherApiEntity objects containing valid weather data
     */
    @Query("""
    SELECT lwa
    FROM LatestWeatherApiEntity lwa
    JOIN FETCH lwa.latestWeather lw
    JOIN FETCH lw.weatherDataList wd
    WHERE lw.timeStamp > :validThreshold
    """)
    List<LatestWeatherApiEntity> findValidWeatherData(@Param("validThreshold") ZonedDateTime validThreshold);


}
