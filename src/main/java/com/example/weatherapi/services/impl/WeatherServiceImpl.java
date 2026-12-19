package com.example.weatherapi.services.impl;

import com.example.weatherapi.api.FmiApi;
import com.example.weatherapi.api.SmhiApi;
import com.example.weatherapi.api.YrApi;
import com.example.weatherapi.cache.ApiStatusCache;
import com.example.weatherapi.cache.CacheDB;
import com.example.weatherapi.cache.MemoryCacheUtils;
import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.entities.ApiStatus;
import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.exceptions.*;
import com.example.weatherapi.services.CityService;
import com.example.weatherapi.services.WeatherApiService;
import com.example.weatherapi.services.WeatherService;
import com.example.weatherapi.util.DataStructures;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

import static com.example.weatherapi.util.CityMapper.toModel;
import static com.example.weatherapi.util.SunriseUtil.getSunriseSunset;
import static com.example.weatherapi.util.WeatherValidation.validateApis;

/**
 * Implementation of WeatherService responsible for fetching, merging and caching
 * weather forecasts from multiple weather apis.<br>
 * Weather data is fetched asynchronously and merged based on matching forecast timestamps.
 * <p>
 * A separate lock is used for each cache key to prevent multiple concurrent requests
 * from fetching the same weather data unnecessarily.
 *
 * @author Erik Wallenius
 * @see WeatherService
 * @see WeatherApiService
 * @see DataStructures
 * @see MemoryCacheUtils
 * @see CacheDB
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Service
public class WeatherServiceImpl implements WeatherService {

    private final CityService cityService;
    private final FmiApi fmiApi;
    private final SmhiApi smhiApi;
    private final YrApi yrApi;
    private final CacheDB cacheDB;
    private final MemoryCacheUtils memoryCacheUtils;

    /**
     * Stores a lock for each cache key to prevent concurrent requests from fetching
     * the same weather data for the same city and combination of apis.
     */
    private final ConcurrentHashMap<String, Lock> locks = new ConcurrentHashMap<>();

    private final ApiStatusCache apiStatusCache;

    private static final String TEMPERATURE = "temperature";
    private static final String WIND_SPEED = "windSpeed";
    private static final String PRECIPITATION = "precipitation";
    private static final String HUMIDITY = "humidity";

    public static final String API_SMHI = "SMHI";
    public static final String API_YR = "YR";
    public static final String API_FMI = "FMI";
    List<String> allAvailableApis = List.of(API_SMHI, API_YR, API_FMI);

    /**
     * Represents a missing or invalid weather measurement that should be ignored
     * when adding measurements to an existing forecast timestamp.
     */
    private static final float INVALID_VALUE = -99f;

    @Autowired
    public WeatherServiceImpl(CityService cityService,
                              SmhiApi smhiApi,
                              YrApi yrApi,
                              FmiApi fmiApi,
                              CacheDB cacheDB,
                              MemoryCacheUtils memoryCacheUtils,
                              ApiStatusCache apiStatusCache
    ) {
        this.cityService = cityService;
        this.fmiApi = fmiApi;
        this.smhiApi = smhiApi;
        this.yrApi = yrApi;
        this.cacheDB = cacheDB;
        this.memoryCacheUtils = memoryCacheUtils;
        this.apiStatusCache = apiStatusCache;
    }

    @Override
    public ResponseEntity<Weather> fetchWeatherMergedResponse(String cityName) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(getWeatherMerged(cityName.toLowerCase()), headers, HttpStatus.OK);
    }

    @Override
    public ResponseEntity<Weather> fetchWeatherMergedCustomApisResponse(String cityName, List<String> enabledApis) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(getWeatherMergedCustomApis(cityName.toLowerCase(), enabledApis), headers, HttpStatus.OK);
    }

    /**
     * Gets the merged weather forecast for the specified city using all enabled weather apis.<br>
     * If no valid cached weather data is found, a lock is acquired for the cache key.
     * The cache is checked again after acquiring the lock to prevent duplicate api requests.
     * @param cityName the name of the city
     * @return the merged Weather object for the city
     * @throws CityNotFoundException if the city is not found in the database
     * @throws ApiDisabledException if all weather apis are disabled
     * @throws RateLimitExceededException if the only enabled api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all enabled apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     * @throws InvalidApiUsageException if an unsupported api or an invalid combination of apis is requested
     */
    public Weather getWeatherMerged(String cityName) {

        List<String> enabledApis = apiStatusCache.getAllApiStatuses().stream()
                .filter(ApiStatus::isActive)
                .map(ApiStatus::getApiName)
                .sorted()
                .toList();
        if(enabledApis.isEmpty()){
            throw new ApiDisabledException("All apis are disabled");
        }

        validateApis(enabledApis, apiStatusCache);

        String key;
        if (isAllApisEnabled(enabledApis)) {
            key = cityName.toLowerCase() + "merged";
        } else {
            key = getKey(cityName, enabledApis);
        }

        Weather weatherFromCache = memoryCacheUtils.getWeatherFromCache(key, cityName, enabledApis);
        if(weatherFromCache != null) {
            return weatherFromCache;
        }

        log.debug("Thread attempting to acquire lock for City: {}", cityName);

        // Keep locks cached (bounded city set → small fixed map) makes a tiny difference in response time
        Lock lock = locks.computeIfAbsent(key, _ -> new ReentrantLock());
        lock.lock();

        try {
            log.debug("Thread acquired lock for City: {} with Merged APIs: {}", cityName, enabledApis);
            weatherFromCache = memoryCacheUtils.getWeatherFromCache(key, cityName, enabledApis);
            if(weatherFromCache != null) {
                return weatherFromCache;
            }

            City city = toModel(cityService.getCityByName(cityName));

            return processAndCacheWeather(enabledApis, key, city);
        } finally {
            lock.unlock();
            log.debug("Thread released lock for City: {} with Merged APIs: {}", cityName, enabledApis);
        }
    }

    /**
     * Gets the weather forecast for the specified city using a custom selection of weather apis.<br>
     * The api names are converted to uppercase, sorted alphabetically and validated
     * before retrieving the weather data.
     * <p>
     * If no apis are specified, the request is forwarded to {@link #getWeatherMerged(String)}.
     * Requests containing all enabled apis also use the default merged forecast when
     * no matching cached weather data is found.
     * @param cityName the name of the city
     * @param enabledApis a list containing the names of the requested weather apis
     * @return the Weather object for the city
     * @throws CityNotFoundException if city is not found in the database
     * @throws InvalidApiUsageException if an unsupported api or an invalid combination of apis is requested
     * @throws ApiDisabledException if a requested api is disabled or all weather apis are disabled
     * @throws ApiConnectionException if a request to an individual weather api fails
     * @throws RateLimitExceededException if an individually requested api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all requested apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     */
    public Weather getWeatherMergedCustomApis(String cityName, List<String> enabledApis) {
        if(enabledApis == null || enabledApis.isEmpty()) {
            return getWeatherMerged(cityName);
        }

        enabledApis = enabledApis.stream()
                .map(String::toUpperCase)
                .distinct()
                .sorted()
                .toList();

        String key = getKey(cityName, enabledApis);

        List<String> allActiveApis = validateApis(enabledApis, apiStatusCache);

        Weather weatherFromCache = memoryCacheUtils.getWeatherFromCache(key, cityName, enabledApis);
        if(weatherFromCache != null) {
            return weatherFromCache;
        }

        if (new HashSet<>(allActiveApis).equals(new HashSet<>(enabledApis))){
            return getWeatherMerged(cityName);
        }

        log.debug("Thread attempting to acquire lock for City: {} with Custom APIs: {}", cityName, enabledApis);

        Lock lock = locks.computeIfAbsent(key, k -> new ReentrantLock());
        lock.lock();

        try {
            log.debug("Thread acquired lock for City: {} with Custom APIs: {}", cityName, enabledApis);
            weatherFromCache = memoryCacheUtils.getWeatherFromCache(key, cityName, enabledApis);
            if(weatherFromCache != null) {
                return weatherFromCache;
            }

            City city = toModel(cityService.getCityByName(cityName));

            if(enabledApis.size() == 1){
                return getWeatherSingleApi(city, enabledApis.get(0));
            }

            return processAndCacheWeather(enabledApis, key, city);
        } finally {
            lock.unlock();
            log.debug("Thread released lock for City: {} with Custom APIs: {}", cityName, enabledApis);
        }
    }

    /**
     * Fetches and merges weather data from the enabled weather apis.<br>
     * Forecast timestamps without a valid weather code are removed before caching.
     * If more than one api successfully returns weather data, the merged forecast
     * is added to the database save queue.
     * <p>
     * Sunrise and sunset times are calculated before the weather data is added to the memory cache.
     * @param enabledApis a list containing the names of the enabled weather apis
     * @param key the cache key for the weather data
     * @param city the City object for the location
     * @return the merged Weather object for the city
     * @throws RateLimitExceededException if the request fails due to rate limiting
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     */
    private Weather processAndCacheWeather(List<String> enabledApis, String key, City city) {

        DataStructures dataStructures = new DataStructures();

        Weather mergedWeather = fetchWeatherData(city, enabledApis, dataStructures);

        mergedWeather.getWeatherData().entrySet().removeIf(entry -> entry.getValue().getWeatherCode() == -1);

        if (dataStructures.successfulApis().size() > 1) {
            cacheDB.saveDB(mergedWeather, dataStructures.successfulApis());
        }

        getSunriseSunset(mergedWeather);

        memoryCacheUtils.putWeatherInCache(key, mergedWeather);

        return mergedWeather;
    }

    /**
     * Gets the weather forecast for the specified city from a single weather api.<br>
     * Only the smhi and yr apis can be requested individually.
     * @param city the City object for the location
     * @param apiName the name of the weather api
     * @return the Weather object for the city
     * @throws InvalidApiUsageException if the specified api is not supported
     * @throws ApiConnectionException if the weather data could not be fetched or parsed
     * @throws ApiDisabledException if the specified api is disabled
     * @throws RateLimitExceededException if the rate limit is exceeded
     */
    private Weather getWeatherSingleApi(City city, String apiName) {
        if(apiName.equalsIgnoreCase(API_SMHI)){
            return smhiApi.getWeatherSmhi(city.getLon(), city.getLat(), city);
        } else if(apiName.equalsIgnoreCase(API_YR)){
            return yrApi.getWeatherYr(city.getLon(), city.getLat(), city);
        }
        throw new InvalidApiUsageException("Unsupported API:" + apiName);
    }

    /**
     * Fetches weather data asynchronously from the enabled weather apis and merges
     * the results based on matching forecast timestamps.<br>
     * The fmi request runs concurrently with the other requests, but its data is
     * processed after at least one of the smhi or yr processing tasks has completed.
     * <p>
     * Once all requests have been processed, the averages are calculated and the
     * weather measurements are rounded to one decimal place.
     * The oldest timestamp from the successful api responses is used as the timestamp
     * of the merged Weather object.
     * @param city the City object for the location
     * @param enabledApis a list containing the names of the enabled weather apis
     * @param dataStructures the data structures used to merge the weather data
     * @return the merged Weather object for the city
     * @throws RateLimitExceededException if the only enabled api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all enabled apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to fetching failures
     */
    private Weather fetchWeatherData(City city, List<String> enabledApis, DataStructures dataStructures) throws WeatherNotFilledException {

        List<CompletableFuture<Void>> futures = new ArrayList<>();
        List<ZonedDateTime> apiTimestamps = Collections.synchronizedList(new ArrayList<>());

        Map<String, Throwable> failedApis = new ConcurrentHashMap<>();

        if (enabledApis.contains(API_SMHI)) {
            CompletableFuture<Void> smhi = fetchAndProcessWeatherData(
                    API_SMHI,
                    smhiApi.fetchWeatherSmhiAsync(city).thenApply(weather -> {
                        apiTimestamps.add(weather.getTimestamp());
                        return weather;
                    }),
                    dataStructures.mergedWeatherData(),
                    dataStructures.updateCountMap(),
                    dataStructures.successfulApis(),
                    failedApis
            );
            futures.add(smhi);
        }

        if (enabledApis.contains(API_YR)) {
            CompletableFuture<Void> yr = fetchAndProcessWeatherData(
                    API_YR,
                    yrApi.fetchWeatherYrAsync(city).thenApply(weather -> {
                        apiTimestamps.add(weather.getTimestamp());
                        return weather;
                    }),
                    dataStructures.mergedWeatherData(),
                    dataStructures.updateCountMap(),
                    dataStructures.successfulApis(),
                    failedApis
            );
            futures.add(yr);
        }

        if (enabledApis.contains(API_FMI)) {
            CompletableFuture<Weather> fmiWeatherFuture = fmiApi.fetchWeatherFmiAsync(city);
            CompletableFuture<Void> fmi = CompletableFuture.anyOf(
                    futures.toArray(new CompletableFuture<?>[0])
            ).thenCompose(_ -> fetchAndProcessWeatherData(
                    API_FMI,
                    fmiWeatherFuture.thenApply(weather -> {
                        apiTimestamps.add(weather.getTimestamp());
                        return weather;
                    }),
                    dataStructures.mergedWeatherData(),
                    dataStructures.updateCountMap(),
                    dataStructures.successfulApis(),
                    failedApis
                    )
            );
            futures.add(fmi);
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        if(dataStructures.mergedWeatherData().isEmpty()) {
            handleApiFailures(failedApis, enabledApis);
        }

        calculateAverages(dataStructures.mergedWeatherData(), dataStructures.updateCountMap());
        setScaleWeatherData(dataStructures.mergedWeatherData());

        ZonedDateTime oldestTimestamp = apiTimestamps.stream()
                .min(ZonedDateTime::compareTo)
                .orElse(ZonedDateTime.now(ZoneId.of("UTC")));

        return Weather.builder()
                .message(createMessage(city, dataStructures.successfulApis()))
                .weatherData(dataStructures.mergedWeatherData())
                .timestamp(oldestTimestamp)
                .city(city)
                .weatherSources(dataStructures.successfulApis())
                .build();
    }

    /**
     * Processes the weather data returned asynchronously by a weather api.<br>
     * Successfully retrieved weather data is merged with the existing weather data
     * and the api is added to the list of successful apis.
     * Failed api requests are recorded together with their corresponding exceptions.
     * @param apiName the name of the weather api
     * @param weatherFuture the CompletableFuture containing the weather data
     * @param mergedWeatherData the merged weather data grouped by forecast timestamp
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     * @param successfulApis the list of apis that successfully returned weather data
     * @param failedApis the map containing failed apis and their corresponding exceptions
     * @return a CompletableFuture that completes when the weather data has been processed
     */
    private CompletableFuture<Void> fetchAndProcessWeatherData(
            String apiName,
            CompletableFuture<Weather> weatherFuture,
            Map<ZonedDateTime, Weather.WeatherData> mergedWeatherData,
            Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap,
            List<String> successfulApis,
            Map<String, Throwable> failedApis) {

        return CompletableFuture.runAsync(() -> weatherFuture
                .exceptionally(e -> {
                    failedApis.put(apiName, e.getCause());
                    return null;
                })
                .thenAccept(weather -> {
                    if (weather != null) {
                        mergeWeatherDataIntoMergedData(
                                weather.getWeatherData(),
                                apiName,
                                mergedWeatherData,
                                updateCountMap
                        );
                        successfulApis.add(apiName);
                    }
                }).join());
    }

    /**
     * Merges weather data from a weather api with the existing weather data
     * based on matching forecast timestamps.<br>
     * Temperature, precipitation, wind speed and humidity are added together
     * and their update counts are increased for later average calculations.
     * Wind direction and weather codes are handled separately.
     * <p>
     * New forecast timestamps can only be added by the smhi and yr apis.
     * The fmi api can only contribute to existing forecast timestamps.
     * <p>
     * This method is synchronized to prevent multiple threads from modifying
     * the merged weather data simultaneously.
     * @param newData the weather data returned by the weather api
     * @param api the name of the weather api
     * @param mergedWeatherData the existing weather data grouped by forecast timestamp
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     */
    private synchronized void mergeWeatherDataIntoMergedData(
            Map<ZonedDateTime, Weather.WeatherData> newData,
            String api,
            Map<ZonedDateTime, Weather.WeatherData> mergedWeatherData,
            Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap) {

        AtomicInteger newDataCount = new AtomicInteger();
        AtomicInteger mergedDataCount = new AtomicInteger();

        newData.forEach((key, newDataItem) -> {
            Weather.WeatherData existingData = mergedWeatherData.get(key);
            if (existingData != null) {
                updateDataField(newDataItem.getTemperature(),
                        existingData::setTemperature,
                        existingData.getTemperature(),
                        key,
                        TEMPERATURE,
                        updateCountMap);
                updateDataField(newDataItem.getPrecipitation(),
                        existingData::setPrecipitation,
                        existingData.getPrecipitation(),
                        key,
                        PRECIPITATION,
                        updateCountMap);
                updateDataField(newDataItem.getWindSpeed(),
                        existingData::setWindSpeed,
                        existingData.getWindSpeed(),
                        key,
                        WIND_SPEED,
                        updateCountMap);
                updateDataField(newDataItem.getHumidity(),
                        existingData::setHumidity,
                        existingData.getHumidity(),
                        key,
                        HUMIDITY,
                        updateCountMap);

                if (newDataItem.getWindDirection() != INVALID_VALUE) {
                    existingData.setWindDirection(
                            getAvgWindDirection(
                                    existingData.getWindDirection(),
                                    newDataItem.getWindDirection()
                            )
                    );
                }
                existingData.setWeatherCode(determineWeatherCode(api,existingData, newDataItem));
                mergedDataCount.incrementAndGet();
            } else if (!api.equals(API_FMI)) {
                mergedWeatherData.put(key, newDataItem);
                updateCount(key, TEMPERATURE, updateCountMap);
                updateCount(key, WIND_SPEED, updateCountMap);
                updateCount(key, PRECIPITATION, updateCountMap);
                updateCount(key, HUMIDITY, updateCountMap);
                newDataCount.incrementAndGet();
            }
        });
        log.info("{} weather data from {}",
                (newDataCount.get() > 0 && mergedDataCount.get() == 0) ? "Added" : "Merged",  api);
    }

    /**
     * Adds a new weather measurement to the existing value and increases the update count
     * for the specified weather attribute and timestamp.<br>
     * New measurements containing {@link #INVALID_VALUE} are ignored.
     * @param newDataValue the new weather measurement
     * @param setter the setter used to update the weather measurement
     * @param existingValue the existing value of the weather measurement
     * @param key the forecast timestamp
     * @param fieldName the name of the weather attribute
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     */
    private void updateDataField(
            float newDataValue,
            Consumer<Float> setter,
            float existingValue,
            ZonedDateTime key,
            String fieldName,
            Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap
    ) {
        if (newDataValue != INVALID_VALUE) {
            setter.accept(existingValue + newDataValue);
            updateCount(key, fieldName, updateCountMap);
        }
    }

    /**
     * Determines which weather code to use when merging weather data.<br>
     * Weather codes from the smhi api take priority over other weather codes.
     * Otherwise, the existing weather code is kept if it is valid.
     * @param api the name of the weather api
     * @param existingData the existing weather data for the forecast timestamp
     * @param newDataItem the new weather data for the forecast timestamp
     * @return the weather code to use for the forecast timestamp
     */
    private int determineWeatherCode(
            String api, Weather.WeatherData existingData, Weather.WeatherData newDataItem) {
        if (api.equals(API_SMHI)) {
            return newDataItem.getWeatherCode();
        } else {
            return existingData.getWeatherCode() > -1 ? existingData.getWeatherCode() : newDataItem.getWeatherCode();
        }
    }

    /**
     * Increases the update count for the specified weather attribute and forecast timestamp.<br>
     * The update count is used when calculating the average weather measurements.
     * @param key the forecast timestamp
     * @param attribute the name of the weather attribute
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     */
    private void updateCount(ZonedDateTime key, String attribute, Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap) {
        updateCountMap.computeIfAbsent(attribute, _ -> new ConcurrentHashMap<>())
                .computeIfAbsent(key, _ -> new ConcurrentHashMap<>())
                .merge(attribute, 1, Integer::sum);
    }

    /**
     * Gets the update count for the specified weather attribute and forecast timestamp.
     * @param key the forecast timestamp
     * @param attribute the name of the weather attribute
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     * @return the update count or 1 if no update count is found
     */
    private int getUpdateCount(ZonedDateTime key, String attribute, Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap) {
        return updateCountMap.getOrDefault(attribute, Collections.emptyMap())
                .getOrDefault(key, Collections.emptyMap())
                .getOrDefault(attribute, 1);
    }

    /**
     * Calculates the average temperature, wind speed, precipitation and humidity
     * for each forecast timestamp.<br>
     * Each weather attribute is divided by its individual update count to account
     * for missing measurements from the weather apis.
     * @param mergedWeatherData the merged weather data grouped by forecast timestamp
     * @param updateCountMap the number of updates for each weather attribute and timestamp
     */
    private void calculateAverages(Map<ZonedDateTime, Weather.WeatherData> mergedWeatherData, Map<String, Map<ZonedDateTime, Map<String, Integer>>> updateCountMap) {
        for (Map.Entry<ZonedDateTime, Weather.WeatherData> entry : mergedWeatherData.entrySet()) {
            ZonedDateTime key = entry.getKey();
            Weather.WeatherData data = entry.getValue();

            data.setTemperature(data.getTemperature() / getUpdateCount(key, TEMPERATURE, updateCountMap));
            data.setWindSpeed(data.getWindSpeed() / getUpdateCount(key, WIND_SPEED, updateCountMap));
            data.setPrecipitation(data.getPrecipitation() / getUpdateCount(key, PRECIPITATION, updateCountMap));
            data.setHumidity(data.getHumidity() / getUpdateCount(key, HUMIDITY, updateCountMap));

        }
    }

    /**
     * Calculates the average of two wind directions using Cartesian coordinates.<br>
     * The wind directions are converted into vectors and added together before
     * being converted back into degrees.
     * <p>
     * This allows wind directions close to 0 and 360 degrees to be averaged correctly.
     * For example, the average of 350 and 10 degrees is 0 degrees.
     * @param existingWindDirection the existing wind direction in degrees
     * @param newDataWindDirection the new wind direction in degrees
     * @return the average wind direction in degrees
     */
    private float getAvgWindDirection(float existingWindDirection, float newDataWindDirection) {
        // Convert wind directions to Cartesian coordinates
        double existingX = Math.cos(Math.toRadians(existingWindDirection));
        double existingY = Math.sin(Math.toRadians(existingWindDirection));
        double newX = Math.cos(Math.toRadians(newDataWindDirection));
        double newY = Math.sin(Math.toRadians(newDataWindDirection));

        // Sum up Cartesian coordinates
        double sumX = existingX + newX;
        double sumY = existingY + newY;

        // Convert back to polar coordinates
        float avgWindDirection = (float) Math.toDegrees(Math.atan2(sumY, sumX));
        if (avgWindDirection < 0) {
            avgWindDirection += 360;
        }
        return avgWindDirection;
    }

    /**
     * Rounds the temperature, wind direction, wind speed, precipitation and humidity
     * to one decimal place using the HALF_UP rounding mode.
     * @param mergedWeatherData the merged weather data grouped by forecast timestamp
     */
    private void setScaleWeatherData(Map<ZonedDateTime, Weather.WeatherData> mergedWeatherData){
        for (Map.Entry<ZonedDateTime, Weather.WeatherData> entry : mergedWeatherData.entrySet()) {
            Weather.WeatherData weatherData = entry.getValue();
            weatherData.setTemperature(BigDecimal.valueOf(weatherData.getTemperature()).setScale(1, RoundingMode.HALF_UP).floatValue());
            weatherData.setWindDirection(BigDecimal.valueOf(weatherData.getWindDirection()).setScale(1, RoundingMode.HALF_UP).floatValue());
            weatherData.setWindSpeed(BigDecimal.valueOf(weatherData.getWindSpeed()).setScale(1, RoundingMode.HALF_UP).floatValue());
            weatherData.setPrecipitation(BigDecimal.valueOf(weatherData.getPrecipitation()).setScale(1, RoundingMode.HALF_UP).floatValue());
            weatherData.setHumidity(BigDecimal.valueOf(weatherData.getHumidity()).setScale(1, RoundingMode.HALF_UP).floatValue());
        }
    }

    /**
     * Creates a message containing the city name and the weather apis that
     * successfully returned weather data.<br>
     * The api names are sorted alphabetically before being added to the message.
     * <p>
     * Example: Merged weather for Stockholm from FMI, SMHI and YR
     * @param city the City object for the location
     * @param successfulApis the list of apis that successfully returned weather data
     * @return the message describing the merged weather forecast
     */
    private String createMessage(City city, List<String> successfulApis){
        List<String> sortedApis = new ArrayList<>(successfulApis);
        Collections.sort(sortedApis);

        StringBuilder messageBuilder = new StringBuilder("Merged weather for ")
                .append(city.getName())
                .append(" from ");

        if (sortedApis.size() == 1) {
            messageBuilder.append(sortedApis.get(0));
        } else {
            messageBuilder.append(String.join(", ", sortedApis.subList(0, sortedApis.size() - 1)))
                    .append(" and ")
                    .append(sortedApis.get(sortedApis.size() - 1));
        }

        return messageBuilder.toString();
    }

    /**
     * Checks whether all available weather apis are enabled.
     * @param allActiveApis a list containing the names of the active weather apis
     * @return true if all available weather apis are enabled, false otherwise
     */
    private boolean isAllApisEnabled(List<String> allActiveApis) {
        return new HashSet<>(allActiveApis).equals(new HashSet<>(allAvailableApis));
    }

    /**
     * Generates a cache key by combining the lowercase city name with the
     * specified api names separated by underscores.
     * <p>
     * Examples:
     * <ul>
     *     <li>stockholmSMHI</li>
     *     <li>stockholmFMI_YR</li>
     * </ul>
     * @param cityName the name of the city
     * @param enabledApis the sorted list of weather api names
     * @return the cache key for the weather data
     */
    private String getKey(String cityName, List<String> enabledApis){
        return cityName.toLowerCase() + String.join("_", enabledApis);
    }

    /**
     * Handles failed weather api requests when no weather data has been retrieved.<br>
     * Determines which exception to throw based on the number of requested apis
     * and the exceptions returned by the failed requests.
     * @param failedApis the map containing failed apis and their corresponding exceptions
     * @param enabledApis a list containing the names of the requested weather apis
     * @throws RateLimitExceededException if the only requested api exceeds its rate limit
     * @throws MultipleRateLimitExceededException if all requested apis exceed their rate limits
     * @throws WeatherNotFilledException if no weather data could be retrieved due to other failures
     */
    private void handleApiFailures(Map<String, Throwable> failedApis, List<String> enabledApis) {
            if (enabledApis.size() == 1 && failedApis.size() == 1 && failedApis.containsKey(enabledApis.get(0))) {
                Throwable originalException = failedApis.values().iterator().next();
                if (originalException instanceof RateLimitExceededException) {
                    throw (RateLimitExceededException) originalException;
                } else {
                    throw new WeatherNotFilledException("Failed to fetch weather data for " + enabledApis.get(0) + ".");
                }
            } else if (enabledApis.size() == failedApis.size() && failedApis.values().stream().allMatch(e -> e instanceof RateLimitExceededException)) {
                throw new MultipleRateLimitExceededException(failedApis);
            } else {
                throw new WeatherNotFilledException(
                        "Could not connect to any weather API. Failed APIs: " + failedApis.keySet() +
                                ". API Status: " + apiStatusCache.getApiStatus()
                );
            }
    }

}