# Selassie's Table: API design

## What I noticed

We already have a reservation controller, service, repository, DTOs and an exception handler. Looking at the controller's create method, it passes the booking details to the service, which checks whether the table exists and then saves the reservation.

I noticed that a retry could create another reservation because nothing identifies it as the same booking attempt. The service also does not check whether the table is already taken. Cancelling a reservation removes its record, so I would also need a way to retain its history.

## My proposed solution

I intend to introduce idempotency through a separate POST endpoint so that existing clients are not required to change their requests.

### Request

```http
POST /api/tables/3/reservations
Content-Type: application/json
Idempotency-Key: 550e8400-e29b-41d4-a716-446655440000
```

```json
{
  "date": "2026-12-24",
  "time": "19:30",
  "partySize": 3,
  "guestName": "Yaa Boateng",
  "phone": "0209988776"
}
```

| Field | What it represents |
|---|---|
| `tableId` | The table the diner chooses; comes from the URI. |
| `Idempotency-Key` | Identifies a particular booking attempt; comes from the header. |
| `date` | The day the diner wants to visit. |
| `time` | The time the diner wants the table. |
| `partySize` | The number of people coming to dine. If I am coming with two friends, it is three. |
| `guestName` | The name under which the booking is made. |
| `phone` | The number the restaurant can use to contact the guest. |

I would use a new request DTO without `tableId` in its body and keep the existing DTO unchanged.

### Successful response

```http
HTTP/1.1 201 Created
Location: /api/reservations/3
Content-Type: application/json
```

```json
{
  "id": 3,
  "tableId": 3,
  "date": "2026-12-24",
  "time": "19:30",
  "partySize": 3,
  "guestName": "Yaa Boateng",
  "phone": "0209988776",
  "status": "CONFIRMED"
}
```

The server generates the reservation ID. I would build the Location from the existing reservation retrieval route rather than append the ID to the new POST URI. The status would be included only in the new response.

## Booking rules

I have chosen a configurable two-hour seating duration, subject to the owner's confirmation. Two confirmed bookings on the same table clash if each starts before the other ends. A 19:00 booking blocks 20:30 but not 21:00. I would calculate the seating window using the date and time together, so a 23:00 booking ends at 01:00 the next day. I would store the end time so configuration changes do not affect existing bookings unless they are rescheduled.

I would use the table's existing `seats` field to check capacity, without defining new table sizes. To reject bookings in the past, I have chosen the server's clock with the `Africa/Accra` time zone, assuming the restaurant operates in Ghana. I would use a fixed clock in tests.

| Rule | Response | `fields` entry |
|---|---|---|
| Party size exceeds the table's seats | 400 | `partySize`: "Party size exceeds the table's seating capacity." |
| Booking date is in the past | 400 | `date`: "Reservation date cannot be in the past." |
| Booking time has already passed today | 400 | `time`: "Reservation time cannot be in the past." |
| Seating overlaps another confirmed booking for the same table | 409 | Empty; the conflict relates to the existing booking. |

I would apply these rules to new bookings and rescheduling, and recheck capacity if the party size changes. A successful retry would skip these business checks.

## How I intend to handle retries

The client must generate one key per booking attempt and reuse it on retry. Instead of hashing, I would compare the original stored request fields because I already have those values.

I would compare the table ID, parsed date and time, party size, guest name and phone from an unchanged copy of the original request, not the current booking. This treats 19:30 and 19:30:00 as equal. I would trim names and phones, keep names case-sensitive and leave phone punctuation unchanged.

I would save the key, original request and reservation ID only on successful creation; rejected requests can be checked again. The key would not expire while the booking is retained, even after cancellation. A failed write must undo any partial booking, history and key changes before releasing the lock, so a retry can start again. A lost response after successful saving does not undo anything.

| Request | Result |
|---|---|
| New key, available seating | 201; create the booking. |
| Same key, same original request | 200; return the same reservation ID, current details, status and Location. |
| Same key, different details | 422; reject the changed request. |
| Different key, overlapping seating | 409; do not create a booking. |

After basic request validation, I would check the key before applying the booking rules.

### Handling simultaneous requests

I would use a single private lock in the singleton reservation service (`synchronized (reservationLock)`). It covers key lookup and comparison, booking checks, and saving the booking, history and key. If the first request succeeds, a simultaneous retry waits, finds the saved key and returns 200. With different keys competing for the same seating, one succeeds and the other gets 409.

The existing POST, PUT and DELETE would use the same lock, as would reservation, availability and history reads. PUT excludes its own booking from the overlap check. I would document the new 400 and 409 rules for existing POST and PUT in OpenAPI and keep their success formats unchanged.

### Alternatives I considered

- **PUT with a client-generated ID:** Can be idempotent, but I want to keep the existing server-generated IDs.
- **One booking per email:** Guests can make several legitimate reservations, and the existing API does not collect email.
- **One booking per table and time:** Cannot distinguish a retry from a different diner's booking attempt.

The required key identifies the attempt; the overlap check protects the table.

## Expected responses

| Status | My reason for using it |
|---|---|
| 201 Created | A new reservation was created. |
| 200 OK | A successful booking is being retried; nothing new is created. |
| 400 Bad Request | Invalid information, missing/blank key, party larger than the table or booking start in the past. |
| 404 Not Found | The selected table does not exist, or a reservation being updated does not exist or is cancelled. |
| 409 Conflict | The requested seating overlaps an existing confirmed booking on that table. |
| 422 Unprocessable Content | A successful key is reused with different booking details. |

I would extend the exception handler so that missing headers and booking conflicts use the existing error format. For example, a missing key would return:

```json
{
  "timestamp": "2026-12-18T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid request",
  "fields": {
    "Idempotency-Key": "An idempotency key is required."
  }
}
```

Capacity and past-time errors would use the same 400 response with the relevant `fields` entry from the booking rules table.

The other responses follow the same format:

**404 Not Found**

```json
{"timestamp":"2026-12-18T12:00:00Z","status":404,"error":"Not Found","message":"Table 99 not found","fields":{}}
```

**409 Conflict**

```json
{"timestamp":"2026-12-18T12:00:00Z","status":409,"error":"Conflict","message":"Table 3 is already reserved during the requested seating","fields":{}}
```

**422 Unprocessable Content**

```json
{"timestamp":"2026-12-18T12:00:00Z","status":422,"error":"Unprocessable Content","message":"Idempotency key already used with different booking details","fields":{}}
```

## History, cancellation and the waitlist

Cancellation marks the booking as CANCELLED and retains its history. DELETE still returns 204; GET and PUT on a cancelled ID return 404 without reviving it. Successful PUT appends an UPDATED event without replacing earlier snapshots.

A late retry returns 200 with the same ID and `"status": "CANCELLED"` so the caller knows the original booking succeeded, rather than receiving a misleading error. Its Location now returns 404, but the retry never revives it. Booking again requires a new key.

To allow the restaurant to reconstruct a booking, I propose `GET /api/reservations/{id}/history`. It would return 200 with an array of events, or 404 if the reservation never existed.

Example history response:

```json
[
  {
    "event": "CREATED",
    "timestamp": "2026-12-18T12:00:00Z",
    "reservation": {"id":3,"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,"guestName":"Yaa Boateng","phone":"0209988776","status":"CONFIRMED"}
  },
  {
    "event": "UPDATED",
    "timestamp": "2026-12-18T12:15:00Z",
    "reservation": {"id":3,"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,"guestName":"Yaa Mensah","phone":"0209988776","status":"CONFIRMED"}
  },
  {
    "event": "CANCELLED",
    "timestamp": "2026-12-18T12:30:00Z",
    "reservation": {"id":3,"tableId":3,"date":"2026-12-24","time":"19:30","partySize":3,"guestName":"Yaa Mensah","phone":"0209988776","status":"CANCELLED"}
  }
]
```

I would keep the seating overlap check in one service method. A future waitlist could reuse it and react to the cancellation event when a seating is freed, without changing the reservation endpoint.

My additional improvement would be `GET /api/availability?date=2026-12-24&time=19:30`, returning 200 with available tables (an empty list if none are free) or 400 for invalid input. This helps diners choose a table; creation would still recheck availability.

```json
[{"id":1,"label":"T1","seats":2,"area":"Window"}]
```

## Known limits

- In-memory bookings, keys and history are lost on restart.
- The lock protects only one running application instance.
- History exposes names and phones without authentication; production would require access control.

## Test plan

| Scenario | Expected result |
|---|---|
| First valid keyed request | 201 with Location and one new reservation. |
| Repeated request with the same key | 200 with the same ID; count unchanged. |
| Two threads use the same key and details | One 201, one 200; only one booking and key. |
| Two threads use different keys for the same seating | One 201, one 409; only one booking. |
| Missing key, unknown table, changed request with saved key | 400, 404 and 422 respectively. |
| Party exceeds seats, past date, past time today | 400 with partySize, date or time in fields. |
| Booking at 19:00, then 21:00 | Both 201; no overlap. |
| Booking at 19:00, then 20:30 | First 201, second 409. |
| Booking at 23:00, then 00:30 next day | First 201, second 409; 01:00 next day is free. |
| Retry after cancellation | 200 with CANCELLED; no new booking. New key can book the released seating. |
| PUT onto its own seating, with no other conflict | 200; UPDATED event appended. |
| PUT onto an occupied seating | 409; original reservation unchanged. |
| PUT on a cancelled ID | 404; booking stays cancelled. |
| Failure while saving a booking, history or key | No partial booking or orphan key remains; retry can succeed. |
| GET history and availability | Correct snapshots, released seating and available tables. |

## Changes during implementation

While building, I changed a few decisions from the design above. I kept the accepted design as it was and list the changes here, with the reason for each.

**A RECORDED event for existing bookings.** The design only had CREATED, UPDATED and CANCELLED events. The two seeded reservations existed before history was kept, so they had no CREATED event, and updating one would have lost its original state. They now start with a RECORDED event, which keeps that state without claiming a creation time I do not know. This also means every reservation has at least one event, so the history endpoint returns 404 only for reservations that never existed.

**The past-date rule applies only to the new endpoint.** The design applied it to new bookings and rescheduling on the existing endpoints too. Two of the existing tests book 24 December 2026 using the real clock, so applying the rule there would make them fail after that date, and the brief requires those tests to keep passing. The existing POST and PUT therefore only gained the overlap and capacity rules.

**The seating length is configurable, but end times are not stored.** The two hours is read from `reservation.seating-duration` in `application.properties`. I did not store each booking's end time: it would have meant changing every place a reservation is created or copied, to protect against a change the brief does not mention. The consequence is that changing the seating length also changes how existing bookings are measured, which I list as a known limit.

**Capacity is rechecked when the table changes too.** The design rechecked capacity when the party size changed. Moving a booking to a smaller table needs the same check, so an update is checked when either the party size or the table changes. An update that changes neither is not blocked, even if the table was made smaller after the booking.

**Invalid query and path parameters use the error format.** The design extended the exception handler for missing headers and booking conflicts. The availability endpoint needed the same for a missing or invalid `date` or `time`, so I added handlers for those. They apply to every endpoint, so an invalid date or id on an existing endpoint now returns the same `ApiError` body with `fields`. The status is still 400.

**No explicit undo after a failed write.** The design said a failed write must undo any partial booking, history and key changes. Instead, all checks run before anything is saved, and the key is saved last, so a key only exists once its booking does. With in-memory storage these saves cannot fail partway, so I did not add undo logic, and the test-plan row for a failure while saving is not tested. With a database, this would be handled by a transaction.
