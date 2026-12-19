package com.selassies.table.service;

import com.selassies.table.dto.ReservationRequest;
import com.selassies.table.dto.ReservationResponse;
import com.selassies.table.exception.NotFoundException;
import com.selassies.table.exception.ConflictException;
import com.selassies.table.model.Reservation;
import com.selassies.table.repository.DiningTableRepository;
import com.selassies.table.repository.ReservationRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
public class ReservationService {

    private final ReservationRepository reservations;
    private final DiningTableRepository tables;
    private static  final Duration SEATING = Duration.ofHours(2);

    public ReservationService(ReservationRepository reservations, DiningTableRepository tables) {
        this.reservations = reservations;
        this.tables = tables;
    }

    public List<ReservationResponse> list(LocalDate date) {
        List<Reservation> found = date == null ? reservations.findAll() : reservations.findByDate(date);
        return found.stream().map(ReservationService::toResponse).toList();
    }

    public ReservationResponse get(Long id) { return toResponse(find(id)); }

    public ReservationResponse create(ReservationRequest request) {
        requireTable(request.tableId());
        requireFreeSeating(request.tableId(), request.date(), request.time(),null);
        
        Reservation saved = reservations
                .save(
                    new Reservation(null, request.tableId(), request.date(),
                    request.time(), request.partySize(), request.guestName(), request.phone())
                );
                
        return toResponse(saved);
    }

    public ReservationResponse update(Long id, ReservationRequest request) {
        find(id);
        requireTable(request.tableId());
        requireFreeSeating(request.tableId(), request.date(), request.time(),id);
         
        Reservation saved = reservations
            .save(
                new Reservation(id, request.tableId(), request.date(),
                request.time(), request.partySize(), request.guestName(), request.phone())
            );
            
        return toResponse(saved);
    }

    public void delete(Long id) {
        find(id);
        reservations.deleteById(id);
    }

    private Reservation find(Long id) {
        return reservations.findById(id).orElseThrow(() -> new NotFoundException("Reservation " + id + " not found"));
    }

    private void requireTable(Long tableId) {
        if (!tables.existsById(tableId)) {
            throw new NotFoundException("Table " + tableId + " not found");
        }
    }
    
    
    private void requireFreeSeating(Long tableId,LocalDate date, LocalTime time, Long excludingId){
        LocalDateTime start = LocalDateTime.of(date,time);
        LocalDateTime end = start.plus(SEATING);
        
        boolean willClash = reservations.findAll()
            .stream()
            .filter(reservation -> reservation.getTableId().equals(tableId) && !reservation.getId().equals(excludingId))
            .anyMatch(reservation ->{
                LocalDateTime otherStart = LocalDateTime.of(reservation.getDate(), reservation.getTime());
                LocalDateTime otherEnd = otherStart.plus(SEATING);
                
                return start.isBefore(otherEnd) && otherStart.isBefore(end);
            });
        
        if(willClash){
            throw new ConflictException("Table " + tableId + " is already reserved during the requested seating");
        }        
        
    }

    static ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(r.getId(), r.getTableId(), r.getDate(), r.getTime(),
                r.getPartySize(), r.getGuestName(), r.getPhone());
    }
}
