package com.selassies.table.model;

import java.time.LocalDate;
import java.time.LocalTime;

// What a keyed booking request asked for, kept with its idempotency key so a retry can be compared with it.
public record BookingAttempt(
    Long tableId,
    LocalDate date,
    LocalTime time,
    int partySize,
    String guestName,
    String phone
) {}
