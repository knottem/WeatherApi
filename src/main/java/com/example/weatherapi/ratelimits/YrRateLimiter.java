package com.example.weatherapi.ratelimits;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Rate limiter for the yr api.<br>
 * YR requires a special agreement for applications exceeding 20 requests per second.
 * This limit applies to the combined traffic from all instances of the application.
 * <p>
 * The default configuration allows 1,000 requests per 5 minutes and 10,000 requests per day.
 * The rate limits can be configured through the application.properties file.
 *
 * @author Erik Wallenius
 * @see RateLimiter
 * @see <a href="https://developer.yr.no/doc/TermsOfService/">YR Terms of Service</a>
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Component
public class YrRateLimiter extends RateLimiter {

    public YrRateLimiter(
            @Value("${yr.rate-limiter.minimum-request-interval-ms:200}") long timePerRequestMs,
            @Value("${yr.rate-limiter.burst-capacity:1000}") long burstCapacity,
            @Value("${yr.rate-limiter.daily-capacity:10000}") long dailyCapacity
    ) {
        super("Yr",
                createRequestBandwidth(timePerRequestMs),
                createBurstBandwidth(burstCapacity),
                createDailyBandwidth(dailyCapacity)
        );
    }
}
