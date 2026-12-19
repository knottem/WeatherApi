package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when an unsupported weather api or an invalid combination of weather apis is requested.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleInvalidApiUsageException(InvalidApiUsageException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class InvalidApiUsageException extends RuntimeException {
    public InvalidApiUsageException(String message) {
        super(message);
    }
}
