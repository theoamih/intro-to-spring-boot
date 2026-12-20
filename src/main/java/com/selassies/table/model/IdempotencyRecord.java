package com.selassies.table.model;

public record IdempotencyRecord(
    BookingAttempt attempt,
    Long reservationId
) { }
