package com.example.weatherapi.ratelimits;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Rate limiter for the fmi api.<br>
 * FMI limits the combined number of requests to its download and view services
 * to 600 requests per 5 minutes.
 * <p>
 * The default configuration allows 600 requests per 5 minutes and 10,000 requests per day.
 * The rate limits can be configured through the application.properties file.
 *
 * @author Erik Wallenius
 * @see RateLimiter
 * @see <a href="https://en.ilmatieteenlaitos.fi/open-data-manual-fmi-wfs-services">FMI Terms and Conditions</a>
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Component
public class FmiRateLimiter extends RateLimiter {

    public FmiRateLimiter(
            @Value("${fmi.rate-limiter.minimum-request-interval-ms:200}") long timePerRequestMs,
            @Value("${fmi.rate-limiter.burst-capacity:600}") long burstCapacity,
            @Value("${fmi.rate-limiter.daily-capacity:10000}") long dailyCapacity) {
        super("Fmi",
                createRequestBandwidth(timePerRequestMs),
                createBurstBandwidth(burstCapacity),
                createDailyBandwidth(dailyCapacity)
        );
    }
}
