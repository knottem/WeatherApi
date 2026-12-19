package com.example.weatherapi.security.configs;


import com.example.weatherapi.security.loggers.LoggingInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuration class for Spring MVC.<br>
 * Registers the LoggingInterceptor used to log incoming requests.
 *
 * @author Erik Wallenius
 * @see LoggingInterceptor
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final LoggingInterceptor loggingInterceptor;

    public WebMvcConfig(LoggingInterceptor loggingInterceptor) {
        this.loggingInterceptor = loggingInterceptor;
    }

    /**
     * Registers the LoggingInterceptor with the interceptor registry.
     * @param registry the registry used to register interceptors
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loggingInterceptor);
    }
}