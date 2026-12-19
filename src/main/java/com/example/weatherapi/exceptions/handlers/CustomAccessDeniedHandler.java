package com.example.weatherapi.exceptions.handlers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;


/**
 * Custom access denied handler for requests to protected endpoints.<br>
 * Logs unauthorized access attempts and returns an HTTP 401 response with an empty response body.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    /**
     * Handles requests where access to an endpoint has been denied.<br>
     * Logs the requested endpoint, IP address and username if available.
     * Requests to /favicon.ico return HTTP 404 without being logged.
     * @param request the incoming HTTP request
     * @param response the HTTP response
     * @param accessDeniedException the exception thrown when access is denied
     * @throws IOException if an error occurs while writing the response
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException) throws IOException {
        String requestURI = URLDecoder.decode(request.getRequestURI(), StandardCharsets.UTF_8);
        if ("/favicon.ico".equals(requestURI)) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null) {
            ip = request.getRemoteAddr();
        }
        String username = request.getUserPrincipal() != null ? request.getUserPrincipal().getName() : null;
        log.warn("Unauthorized access attempt to endpoint: {} from IP: {}{}",
                requestURI, ip, username != null ? " by user: " + username : "");
        // Return 401 Unauthorized with no response body
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setContentLength(0);
        response.flushBuffer();
    }
}
