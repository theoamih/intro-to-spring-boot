package com.selassies.table.service;

import com.selassies.table.dto.ReservationDetailResponse;

public record BookingResult(
    ReservationDetailResponse reservation,
    boolean replayed
) {}
