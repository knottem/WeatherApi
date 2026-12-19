package com.example.weatherapi.security.loggers;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.stereotype.Component;

/**
 * Event listener used to log failed authentication attempts.<br>
 * Requests made by authenticated users are logged by the LoggingInterceptor.
 *
 * @author Erik Wallenius
 * @see LoggingInterceptor
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class LoginAttemptLogger {

    //Disabled this for now since it's not needed for the project, already handling what logged-in users do in LoggingInterceptor.java
     // If you want to see login attempts, uncomment the code below.
    /*
    @EventListener
    public void handleAuthenticationSuccess(AuthenticationSuccessEvent event) {
        log.info("Login successful, Username: {}, Role: {}",
                ((UserDetails) event.getAuthentication().getPrincipal()).getUsername(),
                event.getAuthentication().getAuthorities().toString().replace("[", "").replace("]", "").substring(5));
    }

     */

    /**
     * Logs the username associated with a failed authentication attempt
     * caused by invalid credentials.
     * @param event the authentication failure event
     */
    @EventListener
    public void handleAuthenticationFailure(AuthenticationFailureBadCredentialsEvent event) {
        log.warn("Login failed, Username: {}", event.getAuthentication().getPrincipal());
    }
}