package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when the rate limit of a weather api has been exceeded.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleRateLimitExceededException(RateLimitExceededException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(String message) {
        super(message);
    }
}
