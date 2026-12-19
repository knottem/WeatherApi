package com.example.weatherapi.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Configuration class for caching weather data in memory using Caffeine.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Configuration
@EnableCaching
public class CacheConfig {

    @Value("${cache.time.in.minutes}")
    private int cacheTimeInMinutes;

    /**
     * Creates the cache manager using the configured Caffeine cache builder.
     * @return the configured CacheManager
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCaffeine(caffeineCacheBuilder());
        return cacheManager;
    }

    /**
     * Configures the initial capacity, maximum size and expiration time of the cache.<br>
     * Cache statistics are enabled and the expiration time is determined by the
     * cache.time.in.minutes property.
     * @return the configured Caffeine cache builder
     */
    private Caffeine<Object, Object> caffeineCacheBuilder() {
        return Caffeine.newBuilder()
                .initialCapacity(100)
                .maximumSize(2000)
                .expireAfterWrite(Duration.ofMinutes(cacheTimeInMinutes))
                .recordStats();
    }

}
