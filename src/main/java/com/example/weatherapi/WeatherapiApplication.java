package com.example.weatherapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the WeatherApi application.<br>
 * A Spring Boot REST API that retrieves, merges and caches weather forecasts
 * from the SMHI, FMI and YR weather apis.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@SpringBootApplication
public class WeatherapiApplication {

	/**
	 * Starts the WeatherApi application.
	 * @param args command line arguments passed to the application
	 */
	static void main(String[] args) {
		SpringApplication.run(WeatherapiApplication.class, args);
	}

}
