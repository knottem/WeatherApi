package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when a user is not found in the database.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleUserNotFoundException(UserNotFoundException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(String message) {
        super(message);
    }
}
