package com.selassies.table.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record TableReservationRequest(
    @NotNull LocalDate date,
    @NotNull @Schema(type = "string", example = "19:30") LocalTime time,
    @NotNull @Min(1) Integer partySize,
    @NotBlank String guestName,
    @NotBlank
    @Pattern(regexp = "\\s*\\+?[0-9]{7,15}\\s*", message = "must be 7 to 15 digits, optionally starting with +")
    String phone
) {}
