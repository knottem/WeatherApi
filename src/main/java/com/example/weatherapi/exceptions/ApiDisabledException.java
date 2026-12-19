package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when a requested weather api is disabled or all weather apis are disabled.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleApiDisabledException(ApiDisabledException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class ApiDisabledException extends RuntimeException {
    public ApiDisabledException(String message) {
        super(message);
    }
}

