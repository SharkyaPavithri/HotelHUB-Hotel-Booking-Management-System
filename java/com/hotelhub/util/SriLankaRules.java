package com.hotelhub.util;

import com.hotelhub.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class SriLankaRules {

    public static final ZoneId COLOMBO = ZoneId.of("Asia/Colombo");
    public static final int MAX_STAY_NIGHTS = 30;
    public static final int DEFAULT_ADVANCE_DAYS = 365;

    private static final Set<String> MOBILE_PREFIXES = Set.of("70", "71", "72", "74", "75", "76", "77", "78");
    private static final Set<String> AREA_CODES = Set.of(
            "11", "21", "23", "24", "25", "26", "27",
            "31", "32", "33", "34", "35", "36", "37", "38",
            "41", "45", "47", "51", "52", "54", "55", "57",
            "63", "65", "66", "67", "81", "91");
    private static final Pattern NAME = Pattern.compile(
            "^[\\p{IsLatin}\\p{IsSinhala}\\p{IsTamil}][\\p{IsLatin}\\p{IsSinhala}\\p{IsTamil}\\s.'’-]{0,149}$");
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z][A-Za-z0-9._]{2,29}$");
    private static final Pattern ROOM_NUMBER = Pattern.compile("^[0-9]{2,4}[A-Za-z]?$");
    private static final Pattern CARD_NUMBER = Pattern.compile("^\\d{13,19}$");

    private SriLankaRules() {
    }

    public static LocalDate today() {
        return LocalDate.now(COLOMBO);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(COLOMBO);
    }

    public static String canonicalPhone(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim().replaceAll("[\\s().-]", "");
        if (value.isEmpty()) {
            return "";
        }
        if (value.startsWith("+")) {
            value = value.substring(1);
        }
        if (value.startsWith("0094")) {
            value = value.substring(4);
        } else if (value.startsWith("94") && (value.length() == 11 || value.length() == 12)) {
            value = value.substring(2);
        }
        if (value.length() == 9) {
            value = "0" + value;
        }
        return value;
    }

    public static String phoneError(String value, boolean required) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return required ? "Enter a Sri Lankan phone number." : "";
        }
        String phone = canonicalPhone(trimmed);
        if (!phone.matches("0\\d{9}")) {
            return "Use a 10-digit Sri Lankan number, such as 077 123 4567 or 011 234 5678.";
        }
        String prefix = phone.substring(1, 3);
        if (prefix.startsWith("7")) {
            if (!MOBILE_PREFIXES.contains(prefix)) {
                return "That mobile prefix is not used in Sri Lanka. Use 070, 071, 072, 074, 075, 076, 077, or 078.";
            }
            return "";
        }
        if (!AREA_CODES.contains(prefix)) {
            return "That is not a Sri Lankan area code. Colombo is 011, Kandy is 081, and Galle is 091.";
        }
        return "";
    }

    public static String nameError(String value) {
        String trimmed = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (trimmed.isEmpty()) {
            return "Enter the full name.";
        }
        long letters = trimmed.codePoints().filter(Character::isLetter).count();
        if (letters < 2 || trimmed.length() > 150 || !NAME.matcher(trimmed).matches()) {
            return "Enter the name in English, Sinhala, or Tamil. Initials such as W. A. S. Perera are fine.";
        }
        return "";
    }

    public static String emailError(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return "Enter an email address.";
        }
        if (trimmed.length() > 150 || trimmed.contains("..") || !EMAIL.matcher(trimmed).matches()) {
            return "Enter a working email address, such as name@email.com.";
        }
        return "";
    }

    public static String usernameError(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return "Choose a username.";
        }
        if (!USERNAME.matcher(trimmed).matches()) {
            return "Use 3 to 30 characters, starting with a letter. Digits, dots, and underscores are allowed.";
        }
        return "";
    }

    public static String passwordError(String value) {
        if (value == null || value.isEmpty()) {
            return "Enter a password.";
        }
        if (value.length() < 8 || value.length() > 64 || !value.matches(".*[A-Za-z].*") || !value.matches(".*\\d.*")) {
            return "Use at least 8 characters, including a letter and a number.";
        }
        return "";
    }

    public static String stayError(LocalDate checkIn, LocalDate checkOut, int maxAdvanceDays) {
        if (checkIn == null || checkOut == null) {
            return "Choose both a check-in date and a check-out date.";
        }
        LocalDate today = today();
        if (checkIn.isBefore(today)) {
            return "Check-in cannot be before today in Sri Lanka.";
        }
        if (checkIn.isAfter(today.plusDays(maxAdvanceDays))) {
            return "Rooms can be booked up to " + maxAdvanceDays + " days ahead.";
        }
        if (!checkOut.isAfter(checkIn)) {
            return "Check-out must be later than check-in.";
        }
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_STAY_NIGHTS) {
            return "A stay can be at most 30 nights.";
        }
        return "";
    }

    public static String moneyError(BigDecimal amount, boolean allowZero) {
        if (amount == null) {
            return "Enter an amount in Sri Lankan rupees.";
        }
        if (amount.scale() > 2) {
            return "Enter the amount in rupees, with at most two decimal places.";
        }
        if (allowZero ? amount.signum() < 0 : amount.signum() <= 0) {
            return allowZero ? "The amount cannot be negative." : "Enter an amount greater than zero.";
        }
        return "";
    }

    public static String roomNumberError(String value) {
        if (value == null || !ROOM_NUMBER.matcher(value.trim()).matches()) {
            return "Use a room number such as 201 or 302A.";
        }
        return "";
    }

    public static boolean looksLikeCardNumber(String reference) {
        if (reference == null) {
            return false;
        }
        return CARD_NUMBER.matcher(reference.replaceAll("\\s+", "")).matches();
    }

    public static long nights(LocalDate checkIn, LocalDate checkOut) {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public static BigDecimal roomTotal(BigDecimal nightly, LocalDate checkIn, LocalDate checkOut) {
        return nightly.multiply(BigDecimal.valueOf(nights(checkIn, checkOut))).setScale(2, RoundingMode.HALF_UP);
    }

    public static void reject(Map<String, String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException("Check the highlighted fields.", errors);
        }
    }

    public static Map<String, String> errors() {
        return new LinkedHashMap<>();
    }

    public static void put(Map<String, String> errors, String field, String message) {
        if (message != null && !message.isEmpty()) {
            errors.put(field, message);
        }
    }

    public static String plainText(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String text = value.replace('\u0000', ' ')
                .replaceAll("<[^>]*>", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (text.length() > maxLength) {
            return text.substring(0, maxLength);
        }
        return text;
    }
}
