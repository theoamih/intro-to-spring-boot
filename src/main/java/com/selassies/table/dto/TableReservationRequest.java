package com.selassies.table.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TableReservationRequest(
    @NotNull LocalDate date,
    @NotNull @Schema(type = "string", example = "19:30") LocalTime time,
    @NotNull @Min(1) Integer partySize,
    @NotBlank String guestName,
    @NotBlank String phone
) {}