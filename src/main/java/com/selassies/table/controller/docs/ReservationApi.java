package com.selassies.table.controller.docs;

import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.List;

// OpenAPI documentation for ReservationController. Only describes the API; no behaviour here.
public interface ReservationApi {

    @Operation(summary = "List confirmed reservations, optionally for one date")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Confirmed reservations; cancelled ones are left out",
            content = @Content(
                mediaType = "application/json",
                array = @ArraySchema(schema = @Schema(implementation = ReservationResponse.class))
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The date is not a valid ISO date (YYYY-MM-DD)",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    List<ReservationResponse> list(LocalDate date);

    @Operation(summary = "Get one reservation")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "The reservation",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No reservation with this id, or it has been cancelled",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ReservationResponse get(Long id);

    @Operation(summary = "Get the full history of a reservation, including cancelled ones")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Every recorded event for the reservation, oldest first, each with a snapshot of the reservation at that moment; phone numbers show only their last four digits",
            content = @Content(
                mediaType = "application/json",
                array = @ArraySchema(schema = @Schema(implementation = ReservationEventResponse.class))
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No reservation with this id has ever existed",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    List<ReservationEventResponse> history(Long id);

    @Operation(summary = "Make a reservation (no retry protection; use POST /api/tables/{tableId}/reservations for that)")
    @ApiResponses({
        @ApiResponse(
            responseCode = "201",
            description = "Reservation created; the Location header points to it",
            headers = @Header(
                name = "Location",
                description = "URL of the new reservation, /api/reservations/{id}",
                schema = @Schema(type = "string", format = "uri")
            ),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid request body, the party is larger than the table's seats, or the date or time is in the past",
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
        )
    })
    ResponseEntity<ReservationResponse> create(ReservationRequest request);

    @Operation(summary = "Change a reservation")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "The updated reservation",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid request body, the new party size or table no longer fits, or the booking is moved to a date or time in the past",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No such reservation (or it has been cancelled), or the table does not exist",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "The new seating overlaps another confirmed reservation on that table",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ReservationResponse update(Long id, ReservationRequest request);

    @Operation(summary = "Cancel a reservation; its history is kept")
    @ApiResponses({
        @ApiResponse(
            responseCode = "204",
            description = "Reservation cancelled"
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No such reservation, or it is already cancelled",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ResponseEntity<Void> delete(Long id);
}
