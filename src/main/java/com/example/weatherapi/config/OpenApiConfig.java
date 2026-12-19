package com.example.weatherapi.config;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration class for the OpenAPI documentation.<br>
 * Separates the api documentation into public and authenticated groups.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Configuration
public class OpenApiConfig {

    /**
     * Creates the OpenAPI group containing the publicly available endpoints.
     * @return the public api documentation group
     */
    @Bean
    public GroupedOpenApi publicApi() {
        return GroupedOpenApi.builder()
                .group("public")
                .pathsToMatch(
                        "/error",
                        "/weather/**",
                        "/status/**",
                        "/city/names",
                        "/city/search"
                )
                .build();
    }

    /**
     * Creates the OpenAPI group containing all endpoints, including those requiring authentication.
     * @return the authenticated api documentation group
     */
    @Bean
    public GroupedOpenApi authenticatedApi() {
        return GroupedOpenApi.builder()
                .group("authenticated")
                .pathsToMatch("/**")
                .build();
    }
}
