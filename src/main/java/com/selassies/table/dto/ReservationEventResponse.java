package com.selassies.table.dto;

import java.time.Instant;

import com.selassies.table.model.ReservationEventType;

public record ReservationEventResponse(
    ReservationEventType event,
    Instant timestamp,
    ReservationDetailResponse  reservation
) {}
