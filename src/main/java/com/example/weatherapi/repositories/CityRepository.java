package com.example.weatherapi.repositories;

import com.example.weatherapi.domain.entities.CityEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for managing cities and their geographical coordinates in the database.
 *
 * @author Erik Wallenius
 * @see CityEntity
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Repository
public interface CityRepository extends JpaRepository<CityEntity, String> {

    Optional<CityEntity> findByNameIgnoreCase(String name);
    void deleteByNameIgnoreCase(String name);

    List<CityEntity> findAll();
}