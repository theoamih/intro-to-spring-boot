package com.selassies.table.model;

import java.time.Instant;

public record ReservationEvent(
    ReservationEventType type,
    Instant timestamp,
    Reservation snapshot
) {}
