package com.hotelhub.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenHashTest {

    @Test
    void hashesAreStableAndRandomTokensDiffer() {
        String first = TokenHash.randomToken();
        String second = TokenHash.randomToken();
        assertEquals(64, first.length());
        assertNotEquals(first, second);
        assertEquals(TokenHash.sha256("desk"), TokenHash.sha256("desk"));
        assertEquals(64, TokenHash.sha256("desk").length());
        assertTrue(TokenHash.sha256("<script>").matches("[0-9a-f]{64}"));
    }
}
