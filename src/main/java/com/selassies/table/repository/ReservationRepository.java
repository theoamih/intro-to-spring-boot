package com.selassies.table.repository;

import com.selassies.table.model.Reservation;
import com.selassies.table.model.ReservationStatus;

import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class ReservationRepository {
    private final Map<Long, Reservation> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public ReservationRepository() {
        save(new Reservation(null, 2L, LocalDate.of(2026, 12, 12), LocalTime.of(19, 0), 4, "Ama Owusu", "0244000111", ReservationStatus.CONFIRMED));
        save(new Reservation(null, 1L, LocalDate.of(2026, 12, 12), LocalTime.of(20, 0), 2, "Kofi Mensah", "0201234567", ReservationStatus.CONFIRMED));
    }

    public List<Reservation> findAll() {
        return store
            .values()
            .stream()
            .sorted(Comparator.comparing(Reservation::getId))
            .toList();
    }

    // Filters in memory; with a database this would be a query on the date column.
    public List<Reservation> findByDate(LocalDate date) {
        return findAll()
            .stream()
            .filter(reservation -> reservation.getDate().equals(date))
            .toList();
    }

    public Optional<Reservation> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    public Reservation save(Reservation reservation) {
        Long id = reservation.getId() != null ? reservation.getId() : sequence.incrementAndGet();

        Reservation saved = new Reservation(
            id,
            reservation.getTableId(),
            reservation.getDate(),
            reservation.getTime(),
            reservation.getPartySize(),
            reservation.getGuestName(),
            reservation.getPhone(),
            reservation.getStatus()
        );

        store.put(id, saved);
        return saved;
    }

    // Only used to undo a booking that could not be completed. Cancelling never removes a reservation.
    public void delete(Long id) {
        store.remove(id);
    }
}
