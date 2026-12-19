package com.example.weatherapi.exceptions;

import com.example.weatherapi.exceptions.handlers.CustomExceptionHandler;
import org.springframework.web.context.request.WebRequest;

/**
 * Exception thrown when attempting to create a user with a username that already exists.
 *
 * @author Erik Wallenius
 * @see CustomExceptionHandler#handleUserAlreadyExistsException(UserAlreadyExistsException, WebRequest)
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public class UserAlreadyExistsException extends RuntimeException{
    public UserAlreadyExistsException(String message) {
        super(message);
    }
}
