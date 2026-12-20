package com.selassies.table.controller.docs;

import com.selassies.table.dto.TableResponse;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// OpenAPI documentation for AvailabilityController. Only describes the API; no behaviour here.
public interface AvailabilityApi {

    @Operation(summary = "List the tables that are free for a whole seating starting at this date and time")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Free tables; an empty list if none are free. Booking still re-checks, because a table can be taken in between.",
            content = @Content(
                mediaType = "application/json",
                array = @ArraySchema(schema = @Schema(implementation = TableResponse.class))
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "date or time is missing, is not a valid ISO date (YYYY-MM-DD) or time (HH:mm), or is in the past",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    List<TableResponse> available(
        LocalDate date,
        LocalTime time
    );
}
