package com.example.weatherapi.security.loggers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Interceptor used to log incoming HTTP requests.<br>
 * Logs the requested endpoint, IP address and username if the user is authenticated.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class LoggingInterceptor implements HandlerInterceptor {

    /**
     * Logs incoming HTTP requests before they are handled by the controller.<br>
     * The IP address is retrieved from the X-Forwarded-For header if available,
     * otherwise the remote address is used.
     * <p>
     * Requests containing /error in the URI are excluded from logging.
     * @param request the incoming HTTP request
     * @param response the HTTP response
     * @param handler the handler selected to process the request
     * @return true to allow the request to continue
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String endpoint = URLDecoder.decode(request.getRequestURI(), StandardCharsets.UTF_8);
        if(!endpoint.contains("/error")) {
            String ipAddress = request.getHeader("X-Forwarded-For");
            if(ipAddress == null) ipAddress = request.getRemoteAddr();
            String username = request.getUserPrincipal() != null ? request.getUserPrincipal().getName() : null;
            log.info("Accessed: Endpoint: [{}] from IP: [{}]{}", endpoint, ipAddress, username != null ? " by user: [" + username + "]" : "");
        }
        return true;
    }
}
