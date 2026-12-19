package com.example.weatherapi.controllers;

import com.example.weatherapi.domain.dto.ApiStatusResponse;
import com.example.weatherapi.repositories.ApiStatusRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller that handles requests for the status of the external weather apis.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@RestController
@RequestMapping(path = "/status")
@Tag(name = "Status", description = "Status endpoint")
public class StatusController {

    private final ApiStatusRepository apiStatusRepository;

    public StatusController(final ApiStatusRepository apiStatusRepository){
        this.apiStatusRepository = apiStatusRepository;
    }

    @Operation(
            summary = "Get the status of all weather APIs",
            description = "Returns the status of all external weather APIs."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully retrieved status data", content = @Content(schema = @Schema(implementation = ApiStatusResponse.class))),
            @ApiResponse(responseCode = "503", description = "Service Unavailable", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(path = "/api")
    public ResponseEntity<ApiStatusResponse> getApiStatus(){
        return ResponseEntity.ok(ApiStatusResponse.builder()
                .apis(ApiStatusResponse.ApiStatusDto.from(apiStatusRepository.findAll()))
                .build());
    }
}
