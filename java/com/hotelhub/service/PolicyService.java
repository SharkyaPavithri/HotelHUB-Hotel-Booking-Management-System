package com.hotelhub.service;

import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.HotelPolicy;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.HotelPolicyRepository;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class PolicyService {

    private final HotelPolicyRepository policies;

    public PolicyService(HotelPolicyRepository policies) {
        this.policies = policies;
    }

    public int advanceDays() {
        return integer("max_advance_booking_days", 365);
    }

    public int cancellationHours() {
        return integer("cancellation_hours_before_checkin", 48);
    }

    public int refundPercent() {
        return integer("cancellation_refund_percent", 80);
    }

    public int taxPercent() {
        return integer("tax_percent", 0);
    }

    public boolean requirePaymentToConfirm() {
        return "true".equalsIgnoreCase(text("require_payment_to_confirm", "false"));
    }

    public String text(String key, String fallback) {
        return policies.findByPolicyKey(key).map(HotelPolicy::getPolicyValue).orElse(fallback);
    }

    public HotelPolicy require(String key) {
        return policies.findByPolicyKey(key).orElseThrow(() -> new ResourceNotFoundException("That policy was not found."));
    }

    public void update(String key, String value, UserAccount actor) {
        HotelPolicy policy = require(key);
        validate(key, value);
        policy.setPolicyValue(value.trim());
        policy.setUpdatedBy(actor);
        policy.setUpdatedAt(com.hotelhub.util.SriLankaRules.now());
        policies.save(policy);
    }

    private int integer(String key, int fallback) {
        try {
            return Integer.parseInt(text(key, String.valueOf(fallback)));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void validate(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Enter a policy value.", Map.of("policyValue", "Enter a policy value."));
        }
        String trimmed = value.trim();
        if (key.endsWith("_percent") || key.contains("hours") || key.contains("days")) {
            int number;
            try {
                number = Integer.parseInt(trimmed);
            } catch (NumberFormatException ex) {
                throw new ValidationException("Enter a whole number.", Map.of("policyValue", "Enter a whole number."));
            }
            if (key.endsWith("_percent") && (number < 0 || number > 100)) {
                throw new ValidationException("Use a percent from 0 to 100.", Map.of("policyValue", "Use a percent from 0 to 100."));
            }
            if (key.contains("hours") && (number < 0 || number > 720)) {
                throw new ValidationException("Use hours from 0 to 720.", Map.of("policyValue", "Use hours from 0 to 720."));
            }
            if (key.contains("days") && (number < 1 || number > 365)) {
                throw new ValidationException("Use days from 1 to 365.", Map.of("policyValue", "Use days from 1 to 365."));
            }
        }
        if ("currency_code".equals(key) && !"LKR".equalsIgnoreCase(trimmed)) {
            throw new ValidationException("HotelHUB prices are in LKR.", Map.of("policyValue", "HotelHUB prices are in LKR."));
        }
        if ("require_payment_to_confirm".equals(key) && !trimmed.equalsIgnoreCase("true") && !trimmed.equalsIgnoreCase("false")) {
            throw new ValidationException("Use true or false.", Map.of("policyValue", "Use true or false."));
        }
    }
}
