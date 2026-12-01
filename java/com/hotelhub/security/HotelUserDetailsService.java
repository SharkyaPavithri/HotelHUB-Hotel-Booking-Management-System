package com.hotelhub.security;

import com.hotelhub.repository.UserAccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class HotelUserDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    public HotelUserDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return users.findByUsernameIgnoreCase(username)
                .or(() -> users.findByEmailIgnoreCase(username))
                .map(HotelUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
    }

    public HotelUserDetails loadById(Long userId) {
        return users.findById(userId)
                .map(HotelUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
    }
}
