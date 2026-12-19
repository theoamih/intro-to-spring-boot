package com.selassies.table.repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;


import org.springframework.stereotype.Repository;

@Repository
public class IdempotencyKeyRepository {
    
    private final Map<String, Long> keys = new ConcurrentHashMap<>();
    
    public void save(String key, Long reservationId){
        keys.put(key, reservationId);
    
    }
    
    public Optional<Long> findReservationId(String key){
        return Optional.ofNullable(keys.get(key));
    }
    
}
