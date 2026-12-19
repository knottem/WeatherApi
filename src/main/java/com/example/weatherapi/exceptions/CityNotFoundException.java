package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when a city is not found in the database.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleCityNotFoundException(CityNotFoundException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class CityNotFoundException extends RuntimeException {

    public CityNotFoundException(String message) {
        super(message);
    }
}

