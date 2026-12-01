package com.hotelhub.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenRevocationService {

    private final Map<String, Instant> revoked = new ConcurrentHashMap<>();
    private final Map<Long, Instant> userCutoff = new ConcurrentHashMap<>();

    public void revoke(String tokenId, Instant expiresAt) {
        if (tokenId != null) {
            revoked.put(tokenId, expiresAt);
            revoked.entrySet().removeIf(entry -> entry.getValue().isBefore(Instant.now()));
        }
    }

    public void revokeUser(Long userId) {
        if (userId != null) {
            userCutoff.put(userId, Instant.now());
        }
    }

    public boolean isRevoked(String tokenId) {
        if (tokenId == null) {
            return false;
        }
        Instant expiry = revoked.get(tokenId);
        if (expiry == null) {
            return false;
        }
        if (expiry.isBefore(Instant.now())) {
            revoked.remove(tokenId);
            return false;
        }
        return true;
    }

    public boolean isUserRevoked(Long userId, Instant issuedAt) {
        if (userId == null) {
            return false;
        }
        Instant cutoff = userCutoff.get(userId);
        if (cutoff == null) {
            return false;
        }
        return issuedAt != null && issuedAt.isBefore(cutoff);
    }
}
