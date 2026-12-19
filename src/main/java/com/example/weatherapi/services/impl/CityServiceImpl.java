package com.example.weatherapi.services.impl;

import com.example.weatherapi.cache.CityCache;
import com.example.weatherapi.domain.city.CitySearchResponse;
import com.example.weatherapi.domain.dto.CityDto;
import com.example.weatherapi.domain.entities.CityEntity;
import com.example.weatherapi.domain.city.City;
import com.example.weatherapi.exceptions.CityNotFoundException;
import com.example.weatherapi.exceptions.InvalidCityException;
import com.example.weatherapi.repositories.CityRepository;
import com.example.weatherapi.services.CityService;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

import static com.example.weatherapi.util.CityMapper.toEntity;
import static com.example.weatherapi.util.GeoUtils.haversine;
import static java.util.Comparator.comparingDouble;

/**
 * Implementation of CityService responsible for managing cities in the database.<br>
 * Uses the CityCache when retrieving city names and searching for the closest
 * city based on geographical coordinates.
 *
 * @author Erik Wallenius
 * @see CityService
 * @see CityRepository
 * @see CityCache
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Service
public class CityServiceImpl implements CityService {

    private final CityRepository cityRepository;
    private final CityCache cityCache;

    @Autowired
    public CityServiceImpl(CityRepository cityRepository, CityCache cityCache) {
        this.cityCache = cityCache;
        this.cityRepository = cityRepository;
    }

    @Override
    public CityEntity getCityByName(String name) {
        return cityRepository.findByNameIgnoreCase(name)
                .orElseThrow(() -> new CityNotFoundException("City not found: " + name));
    }

    @Override
    public CityEntity addCity(City city) {
        if(cityRepository.findByNameIgnoreCase(city.getName()).isPresent()) {
            throw new InvalidCityException("City already exists: " + city.getName());
        }
        CityEntity citySaved = cityRepository.save(toEntity(city));
        log.info("A new city has been created: {}", citySaved);
        return citySaved;
    }

    @Override
    public List<CityEntity> getAllCities() {
        return cityRepository.findAll();
    }

    @Override
    @Transactional
    public String deleteCity(String name) {
        Optional<CityEntity> cityOptional = cityRepository.findByNameIgnoreCase(name);
        if(cityOptional.isEmpty()) {
            throw new CityNotFoundException("City not found: " + name);
        }
        CityEntity deletedCity = cityOptional.get();
        cityRepository.deleteByNameIgnoreCase(name);
        log.info("City has been deleted: {}", deletedCity);
        return "City '" + deletedCity.getName() + "' deleted successfully";
    }

    @Override
    public List<CityDto> getAllCityNames() {
        return cityCache.getAllCitiesDto();
    }

    @Override
    public CitySearchResponse searchCity(double lat, double lng) {
        return cityCache.getAllCities().stream()
                .min(comparingDouble(city -> haversine(lat, lng, city.getLat(), city.getLon())))
                .map(cityEntity -> new CitySearchResponse(cityEntity.getName(), cityEntity.getLat(), cityEntity.getLon()))
                .orElse(null);
    }

}
