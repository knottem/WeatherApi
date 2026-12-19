package com.example.weatherapi.exceptions;

/**
 * Exception thrown when weather data could not be fetched or parsed from an external weather api.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class ApiConnectionException extends RuntimeException {
    public ApiConnectionException(String message) {
        super(message);
    }
}
