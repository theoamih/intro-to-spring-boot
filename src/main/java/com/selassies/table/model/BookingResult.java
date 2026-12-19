package com.selassies.table.model;

import com.selassies.table.dto.ReservationDetailResponse;

public record BookingResult(
    ReservationDetailResponse reservation,
    boolean replayed
) {}