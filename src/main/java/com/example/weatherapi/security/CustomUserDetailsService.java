package com.example.weatherapi.security;

import com.example.weatherapi.domain.entities.AuthEntity;
import com.example.weatherapi.repositories.AuthRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;

/**
 * Custom implementation of UserDetailsService used by Spring Security.<br>
 * Retrieves user credentials and roles from the database for authentication.
 *
 * @author Erik Wallenius
 * @see AuthRepository
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final AuthRepository authRepository;

    @Autowired
    public CustomUserDetailsService(AuthRepository authRepository){
        this.authRepository = authRepository;
    }

    /**
     * Loads a user from the database using the specified username.<br>
     * The user's role is prefixed with ROLE_ and assigned as a granted authority.
     * @param username the username of the user to retrieve
     * @return the UserDetails object containing the user's credentials and authorities
     * @throws UsernameNotFoundException if the user is not found in the database
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        AuthEntity authEntity = authRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with username: " + username));

        return new User(authEntity.getUsername(), authEntity.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + authEntity.getRole())));
    }
}
