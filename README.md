# Selassie's Table: Reservations API

This is the Spring Web Fundamentals lab. I was given a working reservations API and asked to add a reserve-a-table feature that is safe when a diner's app retries a request, says clearly when a table is already taken, and never loses a booking's history, without breaking the endpoints the booking app already uses.

The full design, and the reasoning I agreed with my mentor before building, is in [design.md](design.md). This README explains how to run the project, what changed, and why the design holds up now that it is built.

## Where to find things

- [design.md](design.md): the API design accepted at the check-in, and the changes I made while building
- [openapi.yaml](openapi.yaml): the OpenAPI spec, generated from the running application
- `src/test/java/com/selassies/table/`: the tests, described in [Tests](#tests)

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all the tests
```

The API description is at `http://localhost:8080/swagger-ui.html`. To regenerate `openapi.yaml` after changing an endpoint, run the app and:

```bash
curl http://localhost:8080/v3/api-docs.yaml -o openapi.yaml
```

Two settings in `src/main/resources/application.properties` describe the restaurant:

- `reservation.seating-duration=PT2H`: how long a booking holds its table
- `reservation.time-zone=Africa/Accra`: the time zone used to decide whether a date or time is in the past

## Endpoints

| Method | Path | What it does | Status |
| --- | --- | --- | --- |
| GET | `/api/tables` | List the tables | unchanged |
| GET | `/api/tables/{id}` | Fetch one table | unchanged |
| POST | `/api/tables` | Add a table | unchanged |
| PUT | `/api/tables/{id}` | Change a table | can now return 409 when an upcoming confirmed booking would no longer fit |
| DELETE | `/api/tables/{id}` | Remove a table | can now return 409 while the table has upcoming confirmed bookings |
| GET | `/api/reservations` | List reservations (optional `?date=YYYY-MM-DD`) | cancelled bookings are left out |
| GET | `/api/reservations/{id}` | Fetch one reservation | 404 once it is cancelled, as before |
| POST | `/api/reservations` | Make a reservation | can now return 409 (overlapping seating) and 400 (party larger than the table, or a date or time in the past) |
| PUT | `/api/reservations/{id}` | Change a reservation | same new 409 and 400; the past-date check only applies when the booking is moved |
| DELETE | `/api/reservations/{id}` | Cancel a reservation | still 204, but the booking is kept as CANCELLED instead of deleted |
| GET | `/api/reservations/{id}/history` | Every change to a reservation, oldest first, with phone numbers masked | **new** |
| POST | `/api/tables/{tableId}/reservations` | Reserve a table, safe to retry with an `Idempotency-Key` header | **new** |
| GET | `/api/availability?date=&time=` | Tables free for a whole seating at that time | **new** (my improvement) |

Every error uses the existing error format: `timestamp`, `status`, `error`, `message` and `fields`.

## Project structure

```
com.selassies.table
├── controller        HTTP only: turns requests into service calls and results into responses
│   └── docs          OpenAPI documentation for each controller, kept out of the controllers
├── service           the business rules: overlap, capacity, past dates, retry safety, the lock
├── repository        in-memory storage for tables, reservations, history and idempotency keys
├── model             the restaurant's data: Reservation, DiningTable, statuses and history events
├── dto               request and response shapes; entities never leave the service
├── exception         one exception per kind of failure, named after what happened
├── web               GlobalExceptionHandler: turns each exception into a status and error body
└── config            the Clock, so "now" can be fixed in tests
```

## Design rationale

### Keeping the create action safe under retry

A retry looks exactly like a new request, so the server cannot tell "the same diner trying again" from "a different diner wanting the same table" by looking at the booking details. I made the client identify the attempt instead. The app sends an `Idempotency-Key` header with one value per booking attempt and reuses it when it retries.

The server remembers each key with the original request and the reservation it created:

- a new key is booked normally and answered with **201**
- the same key with the same details returns the original reservation with **200**, and nothing new is created
- the same key with different details is rejected with **422**

The key is only saved after a booking succeeds, so a request that was rejected (for example with 409) can be retried and is checked again from the start. I compare against the original request rather than the current reservation, so a booking that was later edited still replays correctly. Names and phones are trimmed before they are compared and saved, and times are compared as times, so `19:30` and `19:30:00` count as the same request.

I put this on a new endpoint because the key has to be required. Requiring it on the existing POST would break the booking app, which does not send one.

### Why each status code

| Status | When | Why this one |
| --- | --- | --- |
| 201 | a new reservation | something was created; `Location` points to it |
| 200 | a retry with the same key | nothing new was created, so 201 would not be true |
| 400 | invalid input, missing or blank key, party too large, a date in the past | the client has to change its request |
| 404 | the table or reservation does not exist | the request is fine, but the thing is not there |
| 409 | the seating overlaps another booking | the request is fine, but it clashes with the current state |
| 422 | a key reused with different details | the client has a bug and must send a new key; I kept it apart from 409 because the client has to react differently |

### Two requests at the same moment

Checking that a table is free and then saving the booking are two steps. Without protection, two requests could both pass the check before either saves. All reservation operations run inside one lock in the service, so only one of them can check and save at a time. The cost is that reservation operations run one after another, which is negligible for in-memory work at a restaurant's volume. A lock per table, or a database, would be the next step if that changed.

### History

Cancelling marks a reservation as CANCELLED instead of deleting it, and every create, update and cancel is recorded as an event with a snapshot of the reservation at that moment. Each `Reservation` object is immutable: an update saves a new object, so an earlier snapshot can never be altered. Bookings that existed before history was kept start with a RECORDED event, so updating them does not lose their original state.

### How the waitlist fits in

The owner plans a waitlist. I do not think adding it would mean redesigning this feature:

- reservations have a status, so a waitlist can add statuses such as WAITLISTED and OFFERED
- the check for whether a seating is free is one service method, which the availability endpoint already reuses; a waitlist would use it too
- a cancellation is recorded as an event, and a freed seating is exactly what a waitlist reacts to
- the 409 response could later point to joining the waitlist without changing its status code

## My improvement: availability

`GET /api/availability?date=2026-12-24&time=19:30` lists the tables that are free for a whole seating starting at that time. Without it, a diner's app can only guess a table and find out it is taken from a 409. With it, the app can show only the tables that are actually free. It uses the same overlap check as booking, so the two can never disagree. Booking still checks again, because a table can be taken between the two calls.

## Tests

There are 69 tests. The 13 tests I was given still pass unchanged. I added six test classes, one per part of the work:

- `ReservationRulesApiTest` (12): overlap on the existing POST and PUT, back-to-back and cross-midnight seatings, party size, bookings and reschedules in the past, and cancellation
- `ReservationHistoryApiTest` (4): the order and snapshots of events, masked phone numbers, RECORDED for seeded bookings, and that a rejected update adds no event
- `TableRulesApiTest` (4): deleting or shrinking a table while it has upcoming confirmed bookings
- `TableReservationApiTest` (24): the keyed endpoint, including **a retry with the same key returning the same reservation without creating a duplicate**, a retry after the booking was edited, 422, missing, blank and overly long keys, phones that are not numbers, invalid and unreadable request bodies, past dates, trimmed names and phones, a retry and a new key after cancellation, and two requests sent at the same moment
- `AvailabilityApiTest` (6): free tables, a booked table disappearing for the whole seating, a seating in the past, and invalid parameters
- `ReservationAtomicityApiTest` (6): a failure while saving a booking's history or idempotency key, or an update's or cancellation's history, leaves nothing half-written, including when the failing save has already written its entry; the repositories are spies made to fail on purpose

What is not covered:

- The two concurrency tests send requests at the same moment, but they cannot force the threads to interleave in the worst possible order, so they show the outcome under concurrent requests rather than proving every ordering.
- Nothing tests a restart, because the data is in memory and is lost by design.
- Changing the seating length in `application.properties` is not tested, and neither is the startup check that it is positive.
- The failure tests break the history and idempotency key saves, not the save of the reservation itself.
- All tests go through HTTP; there are no unit tests for the service on its own.
- The OpenAPI spec is checked by hand, not by a test.

## Known limits

I built this within the scope of the brief: the application keeps its data in memory, as the starter project did, runs as a single instance, and the brief does not ask for authentication or access control. Within that scope, these are the limits I know of, and what I would do about each:

- **Data is lost on restart.** Reservations, history and idempotency keys live in maps inside the repositories. A real deployment would store them in a database. Because storage sits behind the repository layer, that change would not touch the controllers or the service rules.
- **The lock only works for one running instance.** With two instances behind a load balancer, each would have its own lock and its own data, so neither the overlap check nor the idempotency keys would be shared. I would move storage to a database and let it enforce the rules: a unique constraint on the idempotency key, and a row lock or exclusion constraint so two seatings on the same table cannot overlap.
- **The existing POST cannot recognise its own retry.** It has no key, so a retry from the current booking app now gets 409 instead of creating a duplicate. That is safer than before, but the app is told its table is taken. Clients should move to the keyed endpoint.
- **Changing the seating length affects existing bookings.** End times are not stored, so a booking is always measured with the current length from `application.properties`.
- **Idempotency keys are never removed.** In a long-running system they would need an expiry, for example once the reservation's date has passed.
- **History is not protected.** It shows guests' names, and their phone numbers with all but the last four digits hidden, to anyone who can call the API. Since the brief does not cover access control, I left it out; a real deployment would restrict who can read it.
