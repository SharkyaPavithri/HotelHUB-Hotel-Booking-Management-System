package com.hotelhub.security;

import com.hotelhub.exception.ForbiddenException;
import com.hotelhub.model.Customer;
import com.hotelhub.model.UserAccount;
import com.hotelhub.repository.CustomerRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Component
public class CurrentUser {

    private final CustomerRepository customers;

    public CurrentUser(CustomerRepository customers) {
        this.customers = customers;
    }

    public UserAccount account() {
        UserAccount user = optionalAccount();
        if (user == null) {
            throw new BadCredentialsException("Sign in to continue.");
        }
        return user;
    }

    public UserAccount optionalAccount() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof HotelUserDetails details)) {
            return null;
        }
        return details.getUser();
    }

    public Customer customer() {
        UserAccount user = account();
        return customers.findByUserUserId(user.getUserId())
                .orElseThrow(() -> new ForbiddenException("This action is only available to a guest account."));
    }

    public boolean hasAny(String... roles) {
        String role = account().getRole().getRoleName();
        return Arrays.asList(roles).contains(role);
    }

    public void requireAny(String... roles) {
        if (!hasAny(roles)) {
            throw new ForbiddenException("You do not have access to that.");
        }
    }
}
