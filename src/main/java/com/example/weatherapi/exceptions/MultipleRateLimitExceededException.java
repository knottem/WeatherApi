package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

import java.util.Map;

/**
 * Exception thrown when the rate limits of multiple requested weather apis have been exceeded.
 *
 * @author Erik Wallenius
 * @see RateLimitExceededException
 * @see CustomExceptionHandler#handleRateLimitExceededException(RateLimitExceededException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class MultipleRateLimitExceededException extends RateLimitExceededException {

    /**
     * Creates an exception message containing the names of the weather apis
     * that have exceeded their rate limits.
     * @param failedApis a map containing the names of the failed apis and their corresponding exceptions
     */
    public MultipleRateLimitExceededException(Map<String, Throwable> failedApis) {
        super("Rate limit exceeded for multiple APIs " + failedApis.keySet() + ". Please try again later or with different APIs.");
    }

}
