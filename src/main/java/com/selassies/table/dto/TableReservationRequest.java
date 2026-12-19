package com.selassies.table.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TableReservationRequest(
    @NotNull LocalDate date,
    @NotNull LocalTime time,
    @Min(1) int partySize,
    @NotBlank String guestName,
    @NotBlank String phone
) {}