package com.example.weatherapi.repositories;

import com.example.weatherapi.domain.entities.AuthEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for managing users and their authentication details in the database.
 *
 * @author Erik Wallenius
 * @see AuthEntity
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Repository
public interface AuthRepository extends JpaRepository<AuthEntity, Integer> {
    Optional<AuthEntity> findByUsername(String username);
    Optional<AuthEntity> findByUsernameIgnoreCase(String username);
}
