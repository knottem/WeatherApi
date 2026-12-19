package com.example.weatherapi.ratelimits;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Rate limiter for the smhi api.<br>
 * SMHI does not specify a numerical request limit in their general conditions of use.
 * A rate limit is applied to prevent unnecessary load on their services.
 * <p>
 * The default configuration allows 1,000 requests per 5 minutes and 10,000 requests per day.
 * The rate limits can be configured through the application.properties file.
 *
 * @author Erik Wallenius
 * @see RateLimiter
 * @see <a href="https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning">SMHI Conditions of Use</a>
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Component
public class SmhiRateLimiter extends RateLimiter {

    public SmhiRateLimiter(
            @Value("${smhi.rate-limiter.minimum-request-interval-ms:200}") long timePerRequestMs,
            @Value("${smhi.rate-limiter.burst-capacity:1000}") long burstCapacity,
            @Value("${smhi.rate-limiter.daily-capacity:10000}") long dailyCapacity
    ) {
        super("Smhi",
                createRequestBandwidth(timePerRequestMs),
                createBurstBandwidth(burstCapacity),
                createDailyBandwidth(dailyCapacity)
        );
    }
}
