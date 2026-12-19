package com.example.weatherapi.repositories;

import com.example.weatherapi.domain.entities.WeatherDataEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for managing individual weather measurements for each forecast timestamp in the database.
 *
 * @author Erik Wallenius
 * @see WeatherDataEntity
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Repository
public interface WeatherDataRepository extends JpaRepository<WeatherDataEntity, Long> {
}
