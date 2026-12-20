package com.selassies.table.web;

import com.selassies.table.exception.BookingRuleException;
import com.selassies.table.exception.ConflictException;
import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.exception.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    public record ApiError(Instant timestamp, int status, String error, String message, Map<String, String> fields) {}

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> notFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), Map.of());
    }
    
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> conflict(ConflictException exception){
        
        return build(HttpStatus.CONFLICT,exception.getMessage(),Map.of());
    }
    
    @ExceptionHandler(BookingRuleException.class)
    public ResponseEntity<ApiError> bookingRule(BookingRuleException exception){
        return  build(
            HttpStatus.BAD_REQUEST,
            "Invalid request",
            Map.of(
                exception.getField(),
                exception.getMessage()
            ));
    }
    
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> missingHeader(MissingRequestHeaderException exception) {
        return build(
            HttpStatus.BAD_REQUEST,
            "Invalid request",
            Map.of(
                exception.getHeaderName(),
                "An idempotency key is required."
            )
        );
    }
    
    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ResponseEntity<ApiError> keyReused(IdempotencyKeyReusedException exception) {
        return build(
            HttpStatus.UNPROCESSABLE_CONTENT,
            exception.getMessage(),
            Map.of()
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> missingParameter(MissingServletRequestParameterException exception) {
        return build(
            HttpStatus.BAD_REQUEST,
            "Invalid request",
            Map.of(
                exception.getParameterName(),
                "This parameter is required."
            )
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException exception) {
        return build(
            HttpStatus.BAD_REQUEST,
            "Invalid request",
            Map.of(
                exception.getName(),
                "Invalid value '" + exception.getValue() + "'."
            )
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        
        ex.getBindingResult()
            .getFieldErrors()
            .forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
            
        return build(
            HttpStatus.BAD_REQUEST, 
            "Invalid request", 
            fields
        );
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, Map<String, String> fields) {
        return ResponseEntity.status(status)
                .body(
                    new ApiError(
                        Instant.now(), 
                        status.value(), 
                        status.getReasonPhrase(),
                        message,
                        fields
                    ));
    }
}
