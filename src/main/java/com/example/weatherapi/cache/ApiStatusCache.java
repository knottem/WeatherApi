package com.example.weatherapi.cache;

import com.example.weatherapi.domain.entities.ApiStatus;
import com.example.weatherapi.repositories.ApiStatusRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * This class handles the caching of the api statuses.<br>
 * The api statuses are fetched from the database and cached in memory for 10 seconds.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Component
public class ApiStatusCache {

    private final Logger log;
    private final Cache<String, List<ApiStatus>> apiStatusCache;
    private final ApiStatusRepository apiStatusRepository;

    @Autowired
    public ApiStatusCache(ApiStatusRepository apiStatusRepository) {
        this.apiStatusRepository = apiStatusRepository;
        this.log = LoggerFactory.getLogger(ApiStatusCache.class);
        this.apiStatusCache = Caffeine.newBuilder()
                .expireAfterWrite(10, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Gets all api statuses from the cache.<br>
     * If the cache is empty or has expired, the api statuses are fetched from the database.
     * @return a list of all ApiStatus objects
     */
    public List<ApiStatus> getAllApiStatuses() {
        return apiStatusCache.get("apiStatus", key -> {
            log.debug("Fetching API status from the database");
            return apiStatusRepository.findAll();
        });
    }

    /**
     * Gets the status of all apis.
     * @return a map containing the api names and whether they are active
     */
    public Map<String, Boolean> getApiStatus() {
        Map<String, Boolean> apiStatusMap = new HashMap<>();
        List<ApiStatus> apiStatusList = getAllApiStatuses();
        for (ApiStatus apiStatus : apiStatusList) {
            apiStatusMap.put(apiStatus.getApiName(), apiStatus.isActive());
        }
        return apiStatusMap;
    }

    /**
     * Gets the status of the specified api. The api name is case-insensitive.
     * @param apiName the name of the api
     * @return the ApiStatus object for the specified api or null if the api is not found
     */
    public ApiStatus getApiStatus(String apiName) {
        return getAllApiStatuses().stream()
                .filter(s -> apiName.equalsIgnoreCase(s.getApiName()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Removes all api statuses from the cache.
     */
    public void invalidateCache() {
        apiStatusCache.invalidateAll();
    }
}
