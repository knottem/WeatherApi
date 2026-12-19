package com.example.weatherapi.exceptions.handlers;

import com.example.weatherapi.exceptions.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;

import java.net.URI;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.stream.Collectors;

/**
 * Global exception handler for the application.<br>
 * Handles exceptions thrown during request processing and converts them into
 * appropriate HTTP responses using ProblemDetail.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@ControllerAdvice
public class CustomExceptionHandler {

    /**
     * Creates a ProblemDetail object containing the HTTP status, title, error message,
     * problem type and the current timestamp in UTC.
     * @param status the HTTP status of the response
     * @param message the error message
     * @param request the current web request
     * @param type the URI identifying the type of problem
     * @return the configured ProblemDetail object
     */
    private ProblemDetail createProblemDetail(HttpStatus status, String message, WebRequest request, String type) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setType(URI.create(type));
        problem.setTitle(status.getReasonPhrase());
        problem.setDetail(message);
        problem.setProperty("timestamp", ZonedDateTime.now(ZoneId.of("UTC")));
        return problem;
    }

    /**
     * Generates a problem type URN based on the name of the exception.<br>
     * Removes the Exception suffix and converts the remaining name to lowercase
     * with the words separated by hyphens.
     * <p>
     * Example: CityNotFoundException becomes urn:problem-type:city-not-found.
     * @param ex the exception to generate the problem type from
     * @return the generated problem type URN
     */
    private String generateTypeFromException(Throwable ex) {
        return "urn:problem-type:" + ex.getClass().getSimpleName()
                .replace("Exception", "")
                .replaceAll("([a-z])([A-Z])", "$1-$2")
                .toLowerCase();
    }

    /**
     * Handles unexpected exceptions that are not handled by a more specific exception handler.<br>
     * Logs the exception and returns a generic error message to the client.
     * @param ex the exception that was thrown
     * @param request the current web request
     * @return a ProblemDetail object with HTTP status 500
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleException(Exception ex, WebRequest request) {
        log.error("Unexpected error occurred", ex);
        return createProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred. Please try again later.", request, generateTypeFromException(ex));
    }

    @ExceptionHandler(InvalidApiUsageException.class)
    public ProblemDetail handleInvalidApiUsageException(InvalidApiUsageException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.BAD_REQUEST, ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(ApiDisabledException.class)
    public ProblemDetail handleApiDisabledException(ApiDisabledException ex, WebRequest request) {
        log.warn(ex.getMessage());
        return createProblemDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request, generateTypeFromException(ex));
    }

    /**
     * Handles requests that have been aborted by the client.<br>
     * The exception is logged without attempting to send a response to the client.
     * @param ex the exception thrown when the client aborts the request
     */
    @ExceptionHandler(ClientAbortException.class)
    public void handleClientAbortException(ClientAbortException ex) {
        log.warn("Client aborted the request: {}", ex.getMessage());
    }

    @ExceptionHandler(CityNotFoundException.class)
    public ProblemDetail handleCityNotFoundException(CityNotFoundException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.NOT_FOUND, ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(InvalidCityException.class)
    public ProblemDetail handleInvalidCityException(InvalidCityException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.BAD_REQUEST, ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleHttpMessageNotReadable(HttpMessageNotReadableException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.BAD_REQUEST, "Request body is missing or not readable", request, generateTypeFromException(ex));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handleHttpMediaTypeNotSupportedException(HttpMediaTypeNotSupportedException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported Media Type: " + ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFoundException(UserNotFoundException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.NOT_FOUND, ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(UserAlreadyExistsException.class)
    public ProblemDetail handleUserAlreadyExistsException(UserAlreadyExistsException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.BAD_REQUEST, ex.getMessage(), request, generateTypeFromException(ex));
    }

    @ExceptionHandler(WeatherNotFilledException.class)
    public ProblemDetail handleWeatherNotFilledException(WeatherNotFilledException ex, WebRequest request) {
        log.error(ex.getMessage());
        return createProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request,generateTypeFromException(ex));
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ProblemDetail handleRateLimitExceededException(RateLimitExceededException ex, WebRequest request) {
        log.warn(ex.getMessage());
        return createProblemDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request, generateTypeFromException(ex));
    }

    /**
     * Handles validation errors in the request.<br>
     * The validation errors are grouped by field and one error message per field
     * is included in the response.
     * @param ex the exception containing the validation errors
     * @param request the current web request
     * @return a ProblemDetail object with HTTP status 400 containing the validation errors
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleMethodArgumentNotValid(MethodArgumentNotValidException ex, WebRequest request) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.groupingBy(FieldError::getField))
                .values().stream()
                .map(fieldErrors -> fieldErrors.stream().min(Comparator.comparing(FieldError::getDefaultMessage))
                        .map(error -> formatRejectedValue(error) + error.getDefaultMessage())
                        .orElse(""))
                .collect(Collectors.joining(", "));

        log.error("Validation failed: {}", errors);

        return createProblemDetail(HttpStatus.BAD_REQUEST, errors, request, generateTypeFromException(ex));
    }

    /**
     * Formats the rejected value of a field to be included in the validation error message.<br>
     * Passwords, null values and blank strings are excluded from the error message.
     * @param error the field error containing the rejected value
     * @return the formatted rejected value or an empty string if the value should be excluded
     */
    private String formatRejectedValue(FieldError error) {
        if ("password".equalsIgnoreCase(error.getField())) {
            return "";
        }

        Object rejectedValue = error.getRejectedValue();
        return rejectedValue != null && !(rejectedValue instanceof String && ((String) rejectedValue).trim().isEmpty())
                ? "Invalid value: " + rejectedValue + ", "
                : "";
    }
}
