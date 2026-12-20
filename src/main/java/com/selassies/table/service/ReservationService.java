package com.selassies.table.service;

import com.selassies.table.dto.ReservationDetailResponse;
import com.selassies.table.dto.ReservationEventResponse;
import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.dto.TableReservationRequest;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.BookingRuleException;
import com.selassies.table.exception.ConflictException;
import com.selassies.table.exception.IdempotencyKeyReusedException;
import com.selassies.table.model.BookingAttempt;
import com.selassies.table.model.DiningTable;
import com.selassies.table.model.IdempotencyRecord;
import com.selassies.table.model.Reservation;
import com.selassies.table.model.ReservationEvent;
import com.selassies.table.model.ReservationEventType;
import com.selassies.table.model.ReservationStatus;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.IdempotencyKeyRepository;
import com.selassies.table.repository.ReservationHistoryRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class ReservationService {
    private final ReservationRepository reservations;
    private final ReservationHistoryRepository histories;
    private final DiningTableRepository tables;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final Clock clock;

    private final Duration seating;

    private final Object reservationLock = new Object();

    private static final int MAX_KEY_LENGTH = 100;

    public ReservationService(
        ReservationRepository reservations,
        DiningTableRepository tables,
        ReservationHistoryRepository histories,
        IdempotencyKeyRepository idempotencyKeys,
        Clock clock,
        @Value("${reservation.seating-duration}") Duration seating
    ) {
        this.reservations = reservations;
        this.tables = tables;
        this.histories = histories;
        this.idempotencyKeys = idempotencyKeys;
        this.clock = clock;
        this.seating = seating;

        if (seating.isZero() || seating.isNegative()) {
            throw new IllegalStateException(
                "reservation.seating-duration must be a positive duration"
            );
        }

        // At the service construction level to get the seeded data and mark the event as recorded
        reservations
            .findAll()
            .forEach(reservation -> record(ReservationEventType.RECORDED, reservation));
    }

    public List<ReservationResponse> list(LocalDate date) {
        synchronized (reservationLock) {
            List<Reservation> found = date == null
                ? reservations.findAll()
                : reservations.findByDate(date);

            return found
                .stream()
                .filter(reservation -> reservation.getStatus() != ReservationStatus.CANCELLED)
                .map(ReservationService::toResponse)
                .toList();
        }
    }

    public ReservationResponse get(Long id) {
        synchronized (reservationLock) {
            return toResponse(find(id));
        }
    }

    public ReservationResponse create(ReservationRequest request) {
        synchronized (reservationLock) {
            Reservation saved = book(
                new Reservation(
                    null,
                    request.tableId(),
                    request.date(),
                    request.time(),
                    request.partySize(),
                    request.guestName(),
                    request.phone(),
                    ReservationStatus.CONFIRMED
                )
            );

            return toResponse(saved);
        }
    }

    public BookingResult createForTable(
        Long tableId,
        String idempotencyKey,
        TableReservationRequest request
    ) {
        synchronized (reservationLock) {
            if (idempotencyKey.isBlank()) {
                throw new BookingRuleException(
                    "Idempotency-Key",
                    "An idempotency key is required."
                );
            }

            if (idempotencyKey.length() > MAX_KEY_LENGTH) {
                throw new BookingRuleException(
                    "Idempotency-Key",
                    "An idempotency key can be at most " + MAX_KEY_LENGTH + " characters."
                );
            }

            BookingAttempt attempt = new BookingAttempt(
                tableId,
                request.date(),
                request.time(),
                request.partySize(),
                request.guestName().trim(),
                request.phone().trim()
            );

            Optional<IdempotencyRecord> existing = idempotencyKeys.findByKey(idempotencyKey);

            if (existing.isPresent()) {
                if (!existing.get().attempt().equals(attempt)) {
                    throw new IdempotencyKeyReusedException(
                        "Idempotency key already used with different booking details"
                    );
                }

                Reservation original = reservations
                    .findById(existing.get().reservationId())
                    .orElseThrow();

                return new BookingResult(
                    toDetailResponse(original),
                    true
                );
            }

            Reservation saved = book(
                new Reservation(
                    null,
                    tableId,
                    request.date(),
                    request.time(),
                    request.partySize(),
                    attempt.guestName(),
                    attempt.phone(),
                    ReservationStatus.CONFIRMED
                )
            );

            IdempotencyRecord record = new IdempotencyRecord(
                attempt,
                saved.getId()
            );

            try {
                idempotencyKeys.save(
                    idempotencyKey,
                    record
                );
            } catch (RuntimeException failure) {
                idempotencyKeys.delete(
                    idempotencyKey,
                    record
                );
                undoBooking(saved);
                throw failure;
            }

            return new BookingResult(
                toDetailResponse(saved),
                false
            );
        }
    }

    public ReservationResponse update(Long id, ReservationRequest request) {
        synchronized (reservationLock) {
            Reservation existing = find(id);
            DiningTable table = requireTable(request.tableId());

            boolean partyChanged = existing.getPartySize() != request.partySize();
            boolean tableChanged = !existing.getTableId().equals(request.tableId());

            if ((partyChanged || tableChanged) && table.getSeats() < request.partySize()) {
                throw new BookingRuleException(
                    "partySize",
                    "Party size exceeds the table's seating capacity."
                );
            }

            boolean seatingMoved = !existing.getDate().equals(request.date())
                || !existing.getTime().equals(request.time());

            if (seatingMoved) {
                requireNotInPast(
                    request.date(),
                    request.time()
                );
            }

            requireFreeSeating(request.tableId(), request.date(), request.time(), id);

            Reservation saved = reservations
                .save(
                    new Reservation(
                        id,
                        request.tableId(),
                        request.date(),
                        request.time(),
                        request.partySize(),
                        request.guestName(),
                        request.phone(),
                        ReservationStatus.CONFIRMED
                    )
                );

            int eventsBefore = histories.findByReservationId(id).size();

            try {
                record(ReservationEventType.UPDATED, saved);
            } catch (RuntimeException failure) {
                reservations.save(existing);
                histories.truncate(id, eventsBefore);
                throw failure;
            }

            return toResponse(saved);
        }
    }

    public void delete(Long id) {
        synchronized (reservationLock) {
            Reservation reservation = find(id);

            Reservation saved = reservations
                .save(new Reservation(
                    id,
                    reservation.getTableId(),
                    reservation.getDate(),
                    reservation.getTime(),
                    reservation.getPartySize(),
                    reservation.getGuestName(),
                    reservation.getPhone(),
                    ReservationStatus.CANCELLED
                ));

            int eventsBefore = histories.findByReservationId(id).size();

            try {
                record(ReservationEventType.CANCELLED, saved);
            } catch (RuntimeException failure) {
                reservations.save(reservation);
                histories.truncate(id, eventsBefore);
                throw failure;
            }
        }
    }

    public List<ReservationEventResponse> history(Long id) {
        synchronized (reservationLock) {
            List<ReservationEvent> history = histories.findByReservationId(id);

            if (history.isEmpty()) {
                throw new NotFoundException("Reservation " + id + " not found");
            }

            return toEventResponses(history);
        }
    }

    public List<TableResponse> availableTables(
        LocalDate date,
        LocalTime time
    ) {
        synchronized (reservationLock) {
            requireNotInPast(
                date,
                time
            );

            return tables.findAll()
                .stream()
                .filter(table -> isFree(table.getId(), date, time, null))
                .map(TableService::toResponse)
                .toList();
        }
    }

    // Table changes run under the reservation lock, so a booking cannot slip in between the check and the change.
    public DiningTable updateTable(DiningTable changed) {
        synchronized (reservationLock) {
            requireTable(changed.getId());

            boolean tooSmall = upcomingConfirmedOn(changed.getId())
                .anyMatch(reservation -> reservation.getPartySize() > changed.getSeats());

            if (tooSmall) {
                throw new ConflictException(
                    "Table " + changed.getId() + " is too small for an upcoming confirmed reservation"
                );
            }

            return tables.save(changed);
        }
    }

    public void deleteTable(Long tableId) {
        synchronized (reservationLock) {
            requireTable(tableId);

            if (upcomingConfirmedOn(tableId).findAny().isPresent()) {
                throw new ConflictException(
                    "Table " + tableId + " has upcoming confirmed reservations"
                );
            }

            tables.deleteById(tableId);
        }
    }

    private Reservation find(Long id) {
        return reservations
            .findById(id)
            .filter(reservation -> reservation.getStatus() != ReservationStatus.CANCELLED)
            .orElseThrow(() -> new NotFoundException("Reservation " + id + " not found"));
    }

    // Confirmed reservations on this table whose seating has not finished yet.
    private Stream<Reservation> upcomingConfirmedOn(Long tableId) {
        LocalDateTime now = LocalDateTime.now(clock);

        return reservations.findAll()
            .stream()
            .filter(reservation -> reservation.getTableId().equals(tableId)
                && reservation.getStatus() == ReservationStatus.CONFIRMED
                && LocalDateTime.of(reservation.getDate(), reservation.getTime()).plus(seating).isAfter(now));
    }

    private void requireNotInPast(
        LocalDate date,
        LocalTime time
    ) {
        LocalDate today = LocalDate.now(clock);

        if (date.isBefore(today)) {
            throw new BookingRuleException(
                "date",
                "Reservation date cannot be in the past."
            );
        }

        if (date.equals(today) && time.isBefore(LocalTime.now(clock))) {
            throw new BookingRuleException(
                "time",
                "Reservation time cannot be in the past."
            );
        }
    }

    private DiningTable requireTable(Long tableId) {
        return tables
            .findById(tableId)
            .orElseThrow(() -> new NotFoundException("Table " + tableId + " not found"));
    }

    private boolean isFree(
        Long tableId,
        LocalDate date,
        LocalTime time,
        Long excludingId
    ) {
        LocalDateTime start = LocalDateTime.of(date, time);
        LocalDateTime end = start.plus(seating);

        boolean willClash = reservations.findAll()
            .stream()
            .filter(reservation -> reservation.getTableId().equals(tableId)
                && !reservation.getId().equals(excludingId)
                && reservation.getStatus() == ReservationStatus.CONFIRMED)
            .anyMatch(reservation -> {
                LocalDateTime otherStart = LocalDateTime.of(reservation.getDate(), reservation.getTime());
                LocalDateTime otherEnd = otherStart.plus(seating);

                return start.isBefore(otherEnd) && otherStart.isBefore(end);
            });

        return !willClash;
    }

    private void requireFreeSeating(
        Long tableId,
        LocalDate date,
        LocalTime time,
        Long excludingId
    ) {
        if (!isFree(tableId, date, time, excludingId)) {
            throw new ConflictException(
                "Table " + tableId + " is already reserved during the requested seating"
            );
        }
    }

    private Reservation book(Reservation candidate) {
        DiningTable table = requireTable(candidate.getTableId());

        if (table.getSeats() < candidate.getPartySize()) {
            throw new BookingRuleException(
                "partySize",
                "Party size exceeds the table's seating capacity."
            );
        }

        requireNotInPast(
            candidate.getDate(),
            candidate.getTime()
        );

        requireFreeSeating(
            candidate.getTableId(),
            candidate.getDate(),
            candidate.getTime(),
            null
        );

        Reservation saved = reservations.save(candidate);

        try {
            record(ReservationEventType.CREATED, saved);
        } catch (RuntimeException failure) {
            undoBooking(saved);
            throw failure;
        }

        return saved;
    }

    // Removes a booking whose history or idempotency key could not be saved,
    // so a failed request leaves nothing behind and its retry starts again.
    private void undoBooking(Reservation saved) {
        reservations.delete(saved.getId());
        histories.discard(saved.getId());
    }

    private void record(ReservationEventType type, Reservation snapshot) {
        ReservationEvent event = new ReservationEvent(
            type,
            Instant.now(clock),
            snapshot
        );

        histories.append(snapshot.getId(), event);
    }

    static ReservationResponse toResponse(Reservation reservation) {
        return new ReservationResponse(
            reservation.getId(),
            reservation.getTableId(),
            reservation.getDate(),
            reservation.getTime(),
            reservation.getPartySize(),
            reservation.getGuestName(),
            reservation.getPhone()
        );
    }

    static ReservationDetailResponse toDetailResponse(Reservation reservation) {
        return new ReservationDetailResponse(
            reservation.getId(),
            reservation.getTableId(),
            reservation.getDate(),
            reservation.getTime(),
            reservation.getPartySize(),
            reservation.getGuestName(),
            reservation.getPhone(),
            reservation.getStatus()
        );
    }

    static List<ReservationEventResponse> toEventResponses(List<ReservationEvent> events) {
        return events.stream()
            .map(event -> new ReservationEventResponse(
                event.type(),
                event.timestamp(),
                withMaskedPhone(toDetailResponse(event.snapshot()))
            ))
            .toList();
    }

    // History shows only the last four digits of a phone number.
    static ReservationDetailResponse withMaskedPhone(ReservationDetailResponse reservation) {
        String phone = reservation.phone();
        String masked = phone.length() <= 4
            ? "****"
            : "*".repeat(phone.length() - 4) + phone.substring(phone.length() - 4);

        return new ReservationDetailResponse(
            reservation.id(),
            reservation.tableId(),
            reservation.date(),
            reservation.time(),
            reservation.partySize(),
            reservation.guestName(),
            masked,
            reservation.status()
        );
    }
}
