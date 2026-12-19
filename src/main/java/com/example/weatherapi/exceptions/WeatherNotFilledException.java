package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when no weather data could be retrieved from the requested weather apis.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleWeatherNotFilledException(WeatherNotFilledException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class WeatherNotFilledException extends RuntimeException{

    public WeatherNotFilledException(String message) {
        super(message);
    }
}
