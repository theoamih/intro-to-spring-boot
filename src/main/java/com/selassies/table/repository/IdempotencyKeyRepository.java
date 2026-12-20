package com.selassies.table.repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.selassies.table.model.IdempotencyRecord;

@Repository
public class IdempotencyKeyRepository {
    private final Map<String, IdempotencyRecord> keys = new ConcurrentHashMap<>();

    public void save(String key, IdempotencyRecord record) {
        keys.put(key, record);
    }

    public Optional<IdempotencyRecord> findByKey(String key) {
        return Optional.ofNullable(keys.get(key));
    }

    // Only used to undo a booking that could not be completed, inside the service's lock.
    // Removes the key only if it still holds this request's record, never a newer one.
    public void delete(String key, IdempotencyRecord record) {
        keys.remove(key, record);
    }
}
