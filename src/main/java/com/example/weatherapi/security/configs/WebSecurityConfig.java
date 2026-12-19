package com.example.weatherapi.security.configs;

import com.example.weatherapi.domain.UserRole;
import com.example.weatherapi.exceptions.handlers.CustomAccessDeniedHandler;
import com.example.weatherapi.exceptions.handlers.CustomAuthenticationEntryPoint;
import com.example.weatherapi.security.CustomUserDetailsService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * Configuration class for Spring Security.<br>
 * Configures authentication, role-based access to endpoints, cross-origin resource sharing
 * and custom handlers for authentication failures and denied access.
 *
 * @author Erik Wallenius
 * @see CustomAccessDeniedHandler
 * @see CustomAuthenticationEntryPoint
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Configuration
@EnableWebSecurity
public class WebSecurityConfig {

    /**
     * Creates the custom handler used when access to a protected endpoint is denied.
     * @return the CustomAccessDeniedHandler
     */
    @Bean
    public CustomAccessDeniedHandler customAccessDeniedHandler() {
        return new CustomAccessDeniedHandler();
    }

    /**
     * Creates the custom authentication entry point used when authentication is required.
     * @return the CustomAuthenticationEntryPoint
     */
    @Bean
    public CustomAuthenticationEntryPoint customAuthenticationEntryPoint() {
        return new CustomAuthenticationEntryPoint();
    }

    /**
     * Configures the security filter chain for incoming HTTP requests.<br>
     * Access to endpoints is divided into three categories.
     * <ul>
     *     <li>Public endpoints accessible without authentication.</li>
     *     <li>Endpoints accessible to users with the USER or ADMIN role.</li>
     *     <li>Endpoints accessible only to users with the ADMIN role.</li>
     * </ul>
     * HTTP Basic Authentication and CORS are enabled, while CSRF protection is disabled.<br>
     * Custom handlers are registered for authentication failures and denied access.
     * @param http the HttpSecurity object used to configure the security filter chain
     * @return the configured SecurityFilterChain
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {

        http.authorizeHttpRequests(r -> r
                .requestMatchers("/error").permitAll()
                .requestMatchers("/weather/**").permitAll()
                .requestMatchers("/status/**").permitAll()
                .requestMatchers("/actuator/health/**").permitAll()
                .requestMatchers("/city/names").permitAll()
                .requestMatchers("/city/search").permitAll()
                .requestMatchers("/swagger-ui/**").permitAll()
                .requestMatchers("/swagger-ui.html").permitAll()
                .requestMatchers("/v3/api-docs/swagger-config").permitAll()
                .requestMatchers("/v3/api-docs/public").permitAll()
                .requestMatchers("/v3/api-docs/authenticated").hasAnyRole(UserRole.ADMIN.toString(), UserRole.USER.toString())
                .requestMatchers("/city/all").hasAnyRole(UserRole.ADMIN.toString(), UserRole.USER.toString())
                .requestMatchers("/city/delete/**").hasRole(UserRole.ADMIN.toString())
                .requestMatchers("/city/create").hasRole(UserRole.ADMIN.toString())
                .requestMatchers("/city/**").hasRole(UserRole.ADMIN.toString())
                .requestMatchers("/auth/**").hasRole(UserRole.ADMIN.toString())
        );

        http.exceptionHandling(e -> e
                .authenticationEntryPoint(customAuthenticationEntryPoint())
                .accessDeniedHandler(customAccessDeniedHandler())
        );

        http.httpBasic(withDefaults());

        http.cors(cors -> cors.configurationSource(corsConfigurationSource()));

        http.csrf(AbstractHttpConfigurer::disable);

        return http.build();
    }

    /**
     * Creates the authentication manager using a DaoAuthenticationProvider.<br>
     * The CustomUserDetailsService is used to retrieve users from the database
     * and the PasswordEncoder is used to verify their passwords.
     * @param customUserDetailsService the service used to retrieve user details
     * @param passwordEncoder the password encoder used to verify passwords
     * @return the configured AuthenticationManager
     */
    @Bean
    public AuthenticationManager authenticationManager(
            CustomUserDetailsService customUserDetailsService,
            PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(customUserDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /**
     * Configures Cross-Origin Resource Sharing (CORS) for all endpoints.<br>
     * Allows GET and POST requests from all origins, including requests with credentials.
     * All request headers are allowed and preflight responses can be cached for one hour.
     * @return the configured CorsConfigurationSource
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cors = new CorsConfiguration();

        cors.setAllowedOriginPatterns(List.of("*"));
        cors.setAllowedMethods(List.of("GET", "POST"));
        cors.setAllowCredentials(true);
        cors.setAllowedHeaders(List.of("*"));
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

}