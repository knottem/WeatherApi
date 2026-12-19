package com.example.weatherapi.services;

import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.domain.city.CitySearchResponse;
import com.example.weatherapi.domain.dto.CityDto;
import com.example.weatherapi.domain.entities.CityEntity;
import com.example.weatherapi.exceptions.CityNotFoundException;
import com.example.weatherapi.exceptions.InvalidCityException;

import java.util.List;

/**
 * Service interface for managing cities in the application.<br>
 * Contains methods for retrieving, adding and deleting cities,
 * as well as searching for cities based on geographical coordinates.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
public interface CityService {
    /**
     * Gets a city from the database using the specified city name.
     * The city name is case-insensitive.
     * @param name the name of the city
     * @return the CityEntity object for the specified city
     * @throws CityNotFoundException if the city is not found in the database
     */
    CityEntity getCityByName(String name);

    /**
     * Adds a new city to the database.<br>
     * The city name is checked against existing city names regardless of case.
     * @param city the City object containing the city details
     * @return the saved CityEntity object
     * @throws InvalidCityException if the city already exists in the database
     */
    CityEntity addCity(City city);

    /**
     * Gets all cities from the database.
     * @return a list of all CityEntity objects
     */
    List<CityEntity> getAllCities();

    /**
     * Deletes a city from the database using the specified city name.
     * The city name is case-insensitive.
     * @param name the name of the city to delete
     * @return a message confirming that the city has been deleted
     * @throws CityNotFoundException if the city is not found in the database
     */
    String deleteCity(String name);

    /**
     * Gets the names of all cities, including their English names.
     * @return a list of CityDto objects sorted alphabetically by city name
     */
    List<CityDto> getAllCityNames();

    /**
     * Searches for the city closest to the specified geographical coordinates.<br>
     * The distance between the coordinates and each city is calculated using the Haversine formula.
     * @param lat the latitude of the location
     * @param lon the longitude of the location
     * @return a CitySearchResponse containing the name and coordinates of the closest city
     * or null if no cities are available
     */
    CitySearchResponse searchCity(double lat, double lon);
}
