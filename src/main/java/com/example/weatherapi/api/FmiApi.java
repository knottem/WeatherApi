package com.example.weatherapi.api;

import com.example.weatherapi.exceptions.ApiDisabledException;
import com.example.weatherapi.exceptions.RateLimitExceededException;
import com.example.weatherapi.ratelimits.FmiRateLimiter;
import com.example.weatherapi.domain.city.City;

import com.example.weatherapi.domain.weather.Weather;
import com.example.weatherapi.domain.weather.WeatherFmi;
import com.example.weatherapi.exceptions.ApiConnectionException;
import com.example.weatherapi.services.WeatherApiService;
import com.example.weatherapi.util.HttpUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.xml.XmlMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.CompletableFuture;

import static com.example.weatherapi.util.DateUtils.generateFutureTimestamp;
import static com.example.weatherapi.util.WeatherMapper.createBaseWeather;

/**
 * This class handles all the communication with the fmi api.<br>
 * It contains methods for fetching the weather from the fmi api and creating the Weather object for the location.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class FmiApi {

    private final XmlMapper xmlMapper = XmlMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    private final WeatherApiService weatherApiService;
    private final FmiRateLimiter rateLimiter;
    private boolean isTestMode = false;


    @Autowired
    public FmiApi (WeatherApiService weatherApiService, FmiRateLimiter rateLimiter) {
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
     * Creates the URI for fetching weather data from the fmi api.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param timestamp the end time of the weather forecast
     * @return the URI for the fmi api
     */
    private URI getUriFMI(double lon, double lat, String timestamp) {
        return URI.create("https://opendata.fmi.fi/wfs?service=WFS&version=2.0.0&request=getFeature&storedquery_id=ecmwf::forecast::surface::point::timevaluepair&latlon="
                + lat + "," + lon
                + "&endtime=" + timestamp
                + "&parameters=temperature,precipitation1h,humidity");
    }

    /**
     * Gets the weather from the fmi api asynchronously.
     * @param city the City object for the location
     * @return a CompletableFuture containing the Weather object for the location
     */
    @Async
    public CompletableFuture<Weather> fetchWeatherFmiAsync(City city) {
        return CompletableFuture.completedFuture(getWeatherFMI(city.getLon(), city.getLat(), city));
    }

    /**
     * Gets the weather from the fmi api. If the location is in the cache, the weather is returned from the cache.<br>
     * If the location is not in the cache, the weather is fetched from the fmi api and added to the cache before being returned.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the Weather object for the location
     * @throws ApiConnectionException if the connection to the fmi api fails
     * @throws ApiDisabledException if the fmi api is disabled
     * @throws RateLimitExceededException if the rate limit is exceeded
     */
    public Weather getWeatherFMI(double lon, double lat, City city) {
        // First cache check with validation of api status
        Weather weather = weatherApiService.fetchWeatherData("FMI", city, false, false, true, true);
        if (weather != null) {
            return weather;
        }

        try {
            long startTime = System.nanoTime();
            rateLimiter.acquire();

            // Second cache check after rate limiter wait with no validation of api status
            weather = weatherApiService.fetchWeatherData("FMI", city, false, false, true, false);
            if (weather != null) {
                return weather;
            }

            log.info("Fetching weather data from the FMI API for city: {}", city.getName());
            WeatherFmi weatherFmi = fetchWeatherFMI(lon, lat, city);
            weather = createBaseWeather(lon, lat, city, "FMI");
            addWeatherDataFmi(weather, weatherFmi);
            weatherApiService.saveWeatherData("FMI", weather, false, false, true);
            long endTime = System.nanoTime();
            log.debug("FMI API call took {} ms for city: {}", (endTime - startTime) / 1000000, city.getName());
            return weather;
        } catch (InterruptedException e) {
            log.error("Rate limiter interrupted for FMI API", e);
            Thread.currentThread().interrupt();
            throw new RuntimeException("Rate limiter interrupted", e);
        }
    }

    /**
     * Fetches the weather from the fmi api or from a test file, depending on the test mode.<br>
     * The XML response is parsed and converted into a WeatherFmi object.
     * @param lon the longitude of the location
     * @param lat the latitude of the location
     * @param city the City object for the location
     * @return the WeatherFmi object for the location
     * @throws ApiConnectionException if the weather data could not be fetched or parsed
     */
    private WeatherFmi fetchWeatherFMI(double lon, double lat, City city) throws ApiConnectionException {
        try {
            String xmlContent;
            if (isTestMode) {
                String cityName = city.getName().toLowerCase();
                if (cityName.equals("rågsved")) cityName = "rågsvedexample-10days-2.xml";
                if (cityName.equals("stockholm")) cityName = "stockholmExample-2.xml";
                log.info("Using test data for FMI: {}", cityName);

                String resourcePath = "weatherexamples/fmi/" + cityName;
                try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
                    if (inputStream == null) {
                        throw new IOException("Resource not found: " + resourcePath);
                    }
                    xmlContent = new Scanner(inputStream, StandardCharsets.UTF_8).useDelimiter("\\A").next();
                }
            } else {
                URI uri = getUriFMI(lon, lat,
                        generateFutureTimestamp(ZonedDateTime.now(ZoneOffset.UTC), 9));
                HttpResponse<String> response = HttpUtil.getContentFromUrl(uri);

                if (response.statusCode() != 200) {
                    throw new ApiConnectionException("Error: Received status code " + response.statusCode());
                }

                xmlContent = response.body();
            }
            xmlContent = parseXml(xmlContent);
            return xmlMapper.readValue(xmlContent, WeatherFmi.class);
        } catch (Exception e) {
            log.error("Could not connect to FMI API");
            throw new ApiConnectionException("Could not connect to FMI API, please contact the site administrator");
        }
    }

    /**
     * Adds the weather data to the Weather object.<br>
     * The different weather measurements are grouped by their timestamps before being added to the Weather object.
     * @param weather the Weather object for the location
     * @param weatherFmi the WeatherFmi object for the location
     */
    private void addWeatherDataFmi(Weather weather, WeatherFmi weatherFmi) {
        Map<ZonedDateTime, Float> temperatures = new HashMap<>();
        Map<ZonedDateTime, Float> windSpeeds = new HashMap<>();
        Map<ZonedDateTime, Float> windDirections = new HashMap<>();
        Map<ZonedDateTime, Float> precipitations = new HashMap<>();
        Map<ZonedDateTime, Float> humidities = new HashMap<>();

        for (WeatherFmi.FeatureMember member : weatherFmi.getMembers()) {
            WeatherFmi.PointTimeSeriesObservation observation = member.getPointTimeSeriesObservation();
            if (observation != null && observation.getResult() != null) {
                WeatherFmi.MeasurementTimeseries timeseries = observation.getResult().getMeasurementTimeseries();
                if (timeseries != null) {
                    String type = extractRelevantPart(timeseries.getId()).toLowerCase();
                    for (WeatherFmi.MeasurementTimeseries.Point point : timeseries.getPoints()) {
                        WeatherFmi.MeasurementTVP measurement = point.getMeasurementTVP();
                        if (measurement != null) {
                            ZonedDateTime validTime = ZonedDateTime.parse(measurement.getTime());
                            Double value = measurement.getValue();
                            if (value != null) {
                                switch (type) {
                                    case "temperature" -> temperatures.put(validTime, value.floatValue());
                                    case "windspeedms" -> windSpeeds.put(validTime, value.floatValue());
                                    case "winddirection" -> windDirections.put(validTime, value.floatValue());
                                    case "precipitation1h" -> precipitations.put(validTime, value.floatValue());
                                    case "humidity" -> humidities.put(validTime, value.floatValue());
                                }
                            }
                        }
                    }
                }
            }
        }

        for (ZonedDateTime validTime : temperatures.keySet()) {
            float temperature = sanitizeFloat(temperatures.get(validTime));
            float windSpeed = sanitizeFloat(windSpeeds.get(validTime));
            float windDirection = sanitizeFloat(windDirections.get(validTime));
            float precipitation = sanitizeFloat(precipitations.get(validTime));
            float humidity = sanitizeFloat(humidities.get(validTime));
            int weatherCode = -1;
            weather.addWeatherData(validTime, temperature, weatherCode, windSpeed, windDirection, humidity, precipitation);
        }
    }

    /**
     * Checks if the value is null or NaN.
     * @param value the value to check
     * @return -99 if the value is null or NaN, otherwise the original value
     */
    private float sanitizeFloat(Float value) {
        if (value == null || Float.isNaN(value)) {
            return -99;
        }
        return value;
    }

    /**
     * Replaces unescaped ampersands in the param and language query parameters
     * to prevent errors when parsing the XML response.
     * @param xmlContent the XML response from the fmi api
     * @return the corrected XML content
     */
    private String parseXml(String xmlContent) {
        xmlContent = xmlContent.replace("&param=", "&amp;param=").replace("&language=", "&amp;language=");
        return xmlContent;
    }

    /**
     * Extracts the weather parameter from the measurement time series id.
     * @param id the id of the measurement time series
     * @return the part after the last dash, the original id if no dash is found,
     * or an empty string if the id is null
     */
    private String extractRelevantPart(String id) {
        if (id == null) {
            return "";
        }
        int lastDashIndex = id.lastIndexOf('-');
        return lastDashIndex != -1 ? id.substring(lastDashIndex + 1) : id;
    }

}