package com.example.weatherapi.repositories;

import com.example.weatherapi.domain.entities.ApiStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Repository for managing the status of the external weather apis in the database.
 *
 * @author Erik Wallenius
 * @see ApiStatus
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Repository
public interface ApiStatusRepository extends JpaRepository<ApiStatus, UUID> {

    ApiStatus findByApiName(String apiName);

}
