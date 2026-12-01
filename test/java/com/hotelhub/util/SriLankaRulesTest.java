package com.hotelhub.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SriLankaRulesTest {

    @Test
    void acceptsSriLankanNumbers() {
        assertEquals("", SriLankaRules.phoneError("077 123 4567", true));
        assertEquals("", SriLankaRules.phoneError("+94 77 123 4567", true));
        assertEquals("", SriLankaRules.phoneError("011 234 5678", true));
        assertEquals("", SriLankaRules.phoneError("081 223 4567", true));
        assertTrue(SriLankaRules.phoneError("073 123 4567", true).contains("070"));
        assertEquals("0771234567", SriLankaRules.canonicalPhone("+94 77 123 4567"));
    }

    @Test
    void rejectsWeakSecretsAndBadMoney() {
        assertEquals("", SriLankaRules.passwordError("password1"));
        assertTrue(SriLankaRules.passwordError("password").contains("8"));
        assertEquals("", SriLankaRules.moneyError(new BigDecimal("2500.50"), false));
        assertTrue(SriLankaRules.moneyError(new BigDecimal("-1"), false).length() > 0);
        assertTrue(SriLankaRules.looksLikeCardNumber("4111111111111111"));
    }

    @Test
    void stayMustBeInTheFutureAndPricedInNights() {
        LocalDate today = SriLankaRules.today();
        assertEquals("", SriLankaRules.stayError(today.plusDays(1), today.plusDays(3), 365));
        assertTrue(SriLankaRules.stayError(today.minusDays(1), today.plusDays(1), 365).contains("today"));
        assertEquals(new BigDecimal("25000.00"), SriLankaRules.roomTotal(new BigDecimal("12500"), today, today.plusDays(2)));
        assertEquals("", SriLankaRules.nameError("W. A. S. Perera"));
        assertEquals("Need a quiet room.", SriLankaRules.plainText("  <p>Need a quiet room.</p> ", 2000));
        assertEquals("ab", SriLankaRules.plainText("abcdef", 2));
    }
}
