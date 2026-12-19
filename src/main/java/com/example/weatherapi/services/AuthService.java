package com.example.weatherapi.services;

import com.example.weatherapi.domain.Auth;
import com.example.weatherapi.domain.entities.AuthEntity;
import com.example.weatherapi.exceptions.UserAlreadyExistsException;
import com.example.weatherapi.exceptions.UserNotFoundException;

import java.util.List;

/**
 * Service interface for managing users in the application.<br>
 * Contains methods for retrieving existing users and creating new users.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public interface AuthService {

    /**
     * Gets all users from the database.
     * @return a list of all AuthEntity objects
     */
    List<AuthEntity> getAllUsers();

    /**
     * Gets a user from the database using the specified username.
     * @param username the username of the user to retrieve
     * @return the AuthEntity object for the specified user
     * @throws UserNotFoundException if the user is not found in the database
     */
    AuthEntity getUser(String username);

    /**
     * Adds a new user to the database.<br>
     * The username is checked against existing usernames regardless of case.
     * @param auth the Auth object containing the user details
     * @return the saved AuthEntity object
     * @throws UserAlreadyExistsException if the username already exists
     */
    AuthEntity addUser(Auth auth);
}
