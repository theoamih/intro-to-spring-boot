package com.selassies.table.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record ReservationRequest(
        @NotNull Long tableId,
        @NotNull LocalDate date,
        @NotNull @Schema(type = "string", example = "19:30") LocalTime time,
        @Min(1) int partySize,
        @NotBlank String guestName,
        @NotBlank String phone
) {}
