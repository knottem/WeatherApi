package com.example.weatherapi.ratelimits;

import com.example.weatherapi.exceptions.RateLimitExceededException;
import io.github.bucket4j.*;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Abstract class for handling rate limiting of requests to external weather apis using Bucket4j.<br>
 * Each weather api has three separate buckets to control the number of requests.
 * <ul>
 *     <li>Per request bucket - controls how frequently requests can be made.</li>
 *     <li>Burst bucket - limits the number of requests per 5 minutes.</li>
 *     <li>Daily bucket - limits the number of requests per day.</li>
 * </ul>
 * If the per-request bucket is empty, the current thread waits until a token is available.<br>
 * If the burst or daily limit is exceeded, a RateLimitExceededException is thrown.
 *
 * @author Erik Wallenius
 * @see FmiRateLimiter
 * @see SmhiRateLimiter
 * @see YrRateLimiter
 * @see RateLimitExceededException
 * @see <a href="https://github.com/bucket4j/bucket4j">Bucket4j</a>
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
public abstract class RateLimiter {

    private final Bucket perRequestBucket;
    private final Bucket burstBucket;
    private final Bucket dailyBucket;

    private final TimeMeter timeMeter;

    private final long burstCapacity;
    private final long dailyCapacity;
    private final String burstRefillInterval;
    private final String api;

    /**
     * Creates a rate limiter using the system clock with millisecond precision.
     * @param api the name of the api
     * @param perRequestLimit the bandwidth controlling how frequently requests can be made
     * @param burstLimit the bandwidth controlling the number of requests per 5 minutes
     * @param dailyLimit the bandwidth controlling the number of requests per day
     */
    protected RateLimiter(String api, Bandwidth perRequestLimit, Bandwidth burstLimit, Bandwidth dailyLimit) {
        this(api, TimeMeter.SYSTEM_MILLISECONDS, perRequestLimit, burstLimit, dailyLimit);
    }

    /**
     * Creates a rate limiter using the specified TimeMeter.<br>
     * A custom TimeMeter can be provided to simulate the passage of time during testing.
     * @param api the name of the api
     * @param timeMeter the TimeMeter used to track time for the buckets
     * @param perRequestLimit the bandwidth controlling how frequently requests can be made
     * @param burstLimit the bandwidth controlling the number of requests per 5 minutes
     * @param dailyLimit the bandwidth controlling the number of requests per day
     */
    protected RateLimiter(String api, TimeMeter timeMeter, Bandwidth perRequestLimit, Bandwidth burstLimit, Bandwidth dailyLimit) {
        this.api = api;
        this.timeMeter = timeMeter;
        this.perRequestBucket = Bucket.builder().addLimit(perRequestLimit).withCustomTimePrecision(timeMeter).build();
        this.burstBucket = Bucket.builder().addLimit(burstLimit).withCustomTimePrecision(timeMeter).build();
        this.dailyBucket = Bucket.builder().addLimit(dailyLimit).withCustomTimePrecision(timeMeter).build();
        this.burstCapacity = burstLimit.getCapacity();
        this.dailyCapacity = dailyLimit.getCapacity();
        this.burstRefillInterval = formatDuration(burstLimit.getRefillPeriodNanos());
    }

    /**
     * Creates a bandwidth with a capacity of one token.<br>
     * The token is replenished at the specified interval to control how frequently requests can be made.
     * @param timePerRequestMs the token refill interval in milliseconds
     * @return the configured Bandwidth for individual requests
     */
    public static Bandwidth createRequestBandwidth(long timePerRequestMs) {
        return Bandwidth.builder()
                .capacity(1)
                .refillIntervally(1, Duration.ofMillis(timePerRequestMs))
                .initialTokens(1)
                .build();
    }

    /**
     * Creates a bandwidth that limits the number of requests per 5 minutes.<br>
     * All tokens are replenished every 5 minutes.
     * @param burstCapacity the maximum number of requests allowed per refill interval
     * @return the configured Bandwidth for the burst limit
     */
    public static Bandwidth createBurstBandwidth(long burstCapacity) {
        return Bandwidth.builder()
                .capacity(burstCapacity)
                .refillIntervally(burstCapacity, Duration.ofMinutes(5))
                .initialTokens(burstCapacity)
                .build();
    }

    /**
     * Creates a bandwidth that limits the number of requests per day.<br>
     * All tokens are replenished every 24 hours.
     * @param dailyCapacity the maximum number of requests allowed per refill interval
     * @return the configured Bandwidth for the daily limit
     */
    public static Bandwidth createDailyBandwidth(long dailyCapacity) {
        return Bandwidth.builder()
                .capacity(dailyCapacity)
                .refillIntervally(dailyCapacity, Duration.ofDays(1))
                .initialTokens(dailyCapacity)
                .build();
    }

    /**
     * Waits until a token is available in the per-request bucket before checking the burst and daily limits.<br>
     * If both limits allow the request, one token is consumed from each of the remaining buckets.
     * <p>
     * If the burst or daily limit is exceeded, an exception is thrown containing
     * the name of the api, the exceeded limit and the remaining wait time.
     * @throws InterruptedException if the thread is interrupted while waiting for a token
     * @throws RateLimitExceededException if the burst or daily rate limit is exceeded
     */
    public void acquire() throws InterruptedException {
        long startTime = System.currentTimeMillis();

        perRequestBucket.asBlocking().consume(1);

        // Check burst limit
        if (!burstBucket.tryConsume(1)) {
            throw new RateLimitExceededException(
                    "Rate limit exceeded for " + api +
                    ". The " + api + " API allows up to " + burstCapacity +
                            " requests per " + burstRefillInterval + ". Please try again in " + formatDuration(getTimeToWait(burstBucket, timeMeter)) + "."
            );
        }

        // Check daily limit
        if (!dailyBucket.tryConsume(1)) {
            throw new RateLimitExceededException(
                    "Rate limit exceeded for " + api +
                            ". The " + api + " API allows up to " + dailyCapacity +
                            " requests per day. Please try again in " + formatDuration(getTimeToWait(dailyBucket, timeMeter)) + "."
            );
        }

        log.debug("Rate limit check for {} took {} ms", api, System.currentTimeMillis() - startTime);
    }

    /**
     * Calculates the time remaining until the specified bucket is completely refilled.
     * @param bucket the bucket to check
     * @param timeMeter the TimeMeter used to determine the current time
     * @return the remaining time in nanoseconds until the bucket is completely refilled
     */
    private long getTimeToWait(Bucket bucket, TimeMeter timeMeter) {
        return bucket.asVerbose().getAvailableTokens().getState()
                .calculateFullRefillingTime(timeMeter.currentTimeNanos());
    }

    /**
     * Converts a duration in nanoseconds into a readable string containing hours,
     * minutes or seconds depending on the duration.
     * <p>
     * Examples:
     * <ul>
     *     <li>2 hours and 30 minutes</li>
     *     <li>4 minutes and 15 seconds</li>
     *     <li>45 seconds</li>
     * </ul>
     * @param nanos the duration in nanoseconds
     * @return the formatted duration
     */
    private String formatDuration(long nanos) {
        long hours = TimeUnit.NANOSECONDS.toHours(nanos);
        if (hours > 0) {
            long minutes = TimeUnit.NANOSECONDS.toMinutes(nanos) % 60;
            return minutes == 0 ? hours + " hours" : hours + " hours and " + minutes + " minutes";
        }
        long minutes = TimeUnit.NANOSECONDS.toMinutes(nanos);
        if (minutes > 0) {
            long seconds = TimeUnit.NANOSECONDS.toSeconds(nanos) % 60;
            return seconds == 0 ? minutes + " minutes" : minutes + " minutes and " + seconds + " seconds";
        }
        return TimeUnit.NANOSECONDS.toSeconds(nanos) + " seconds";
    }
}
