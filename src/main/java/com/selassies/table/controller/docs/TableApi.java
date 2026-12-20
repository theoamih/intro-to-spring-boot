package com.selassies.table.controller.docs;

import com.selassies.table.dto.TableRequest;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;

import java.util.List;

// OpenAPI documentation for TableController. Only describes the API; no behaviour here.
public interface TableApi {

    @Operation(summary = "List the tables")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "All tables",
            content = @Content(
                mediaType = "application/json",
                array = @ArraySchema(schema = @Schema(implementation = TableResponse.class))
            )
        )
    })
    List<TableResponse> list();

    @Operation(summary = "Get one table")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "The table",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TableResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No table with this id",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    TableResponse get(Long id);

    @Operation(summary = "Add a table")
    @ApiResponses({
        @ApiResponse(
            responseCode = "201",
            description = "Table created; the Location header points to it",
            headers = @Header(
                name = "Location",
                description = "URL of the new table, /api/tables/{id}",
                schema = @Schema(type = "string", format = "uri")
            ),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TableResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid request body",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ResponseEntity<TableResponse> create(TableRequest request);

    @Operation(summary = "Change a table")
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "The updated table",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TableResponse.class))
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid request body, or the id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No table with this id",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "The table would be too small for an upcoming confirmed reservation",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    TableResponse update(Long id, TableRequest request);

    @Operation(summary = "Remove a table")
    @ApiResponses({
        @ApiResponse(
            responseCode = "204",
            description = "Table removed"
        ),
        @ApiResponse(
            responseCode = "400",
            description = "The id is not a number",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "No table with this id",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "The table has upcoming confirmed reservations",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))
        )
    })
    ResponseEntity<Void> delete(Long id);
}
