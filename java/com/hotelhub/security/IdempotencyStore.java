package com.hotelhub.security;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class IdempotencyStore {

    private static final long TTL_SECONDS = 15 * 60;

    private final Map<String, Entry> cache = new ConcurrentHashMap<>();

    public Optional<Object> get(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        Entry entry = cache.get(key.trim());
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            cache.remove(key.trim());
            return Optional.empty();
        }
        return Optional.ofNullable(entry.value());
    }

    public void put(String key, Object value) {
        if (key == null || key.isBlank()) {
            return;
        }
        cache.put(key.trim(), new Entry(value, Instant.now().plusSeconds(TTL_SECONDS)));
    }

    private record Entry(Object value, Instant expiresAt) {
    }
}
