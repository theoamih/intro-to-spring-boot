package com.selassies.table.repository;


import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Repository;


import com.selassies.table.model.ReservationEvent;

@Repository
public class ReservationHistoryRepository{
    
    private final Map<Long,List<ReservationEvent>> history = new ConcurrentHashMap<>();
    
    
    public void append(Long reservationId, ReservationEvent reservationEvent){
        history.computeIfAbsent(reservationId, key -> new CopyOnWriteArrayList<>()).add(reservationEvent);
    }
    
   public List<ReservationEvent> findByReservationId(Long reservationId) {
        return List.copyOf(history.getOrDefault(reservationId, List.of()));
    }

    // Only used to undo a booking that could not be completed. The history of real bookings is never removed.
    public void discard(Long reservationId) {
        history.remove(reservationId);
    }
}