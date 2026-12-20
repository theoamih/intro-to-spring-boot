package com.selassies.table.controller.docs;

import com.selassies.table.dto.ReservationDetailResponse;
import com.selassies.table.dto.TableReservationRequest;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;

// OpenAPI documentation for TableReservationController. Only describes the API; no behaviour here.
public interface TableReservationApi {

    @Operation(
        summary = "Reserve a table; safe to retry with the same Idempotency-Key",
        parameters = @Parameter(
            name = "Idempotency-Key",
            in = ParameterIn.HEADER,
            required = true,
            description = "One value per booking attempt (for example a UUID). Send the same value when retrying after a timeout; a retry returns the original reservation instead of creating another."
        )
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "201",
            description = "Reservation created; the Location header points to /api/reservations/{id}",
            headers = @Header(
                name = "Location",
                description = "URL of the new reservation, /api/reservations/{id}",
                schema = @Schema(type = "string", format = "uri")
            ),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationDetailResponse.class))
        ),
        @ApiResponse(
            responseCode = "200",
            description = "Retry of an earlier successful request with the same key and details; the original reservation is returned with its current status and nothing new is created",
            headers = @Header(
                name = "Location",
                description = "URL of the original reservation, /api/reservations/{id}",
                schema = @Schema(type = "string", format = "uri")
            ),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationDetailResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid request body, missing or blank Idempotency-Key, party larger than the table's seats, or a date or time in the past",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "The table does not exist",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "The table is already reserved for an overlapping seating",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "422",
            description = "The Idempotency-Key was already used with different booking details",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ResponseEntity<ReservationDetailResponse> create(
        Long tableId,
        String idempotencyKey,
        TableReservationRequest request
    );
}
