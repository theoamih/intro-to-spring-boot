package com.selassies.table.model;

import com.selassies.table.dto.ReservationRequest;

public record IdempotencyRecord(
    ReservationRequest attempt,
    Long reservationId
) { }
