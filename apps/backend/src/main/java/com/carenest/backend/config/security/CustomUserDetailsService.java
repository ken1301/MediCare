package com.carenest.backend.config.security;

import com.carenest.backend.features.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import static com.carenest.backend.features.auth.support.EmailCanonicalizer.canonicalize;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String canonicalEmail = canonicalize(email);
        return userRepository.findByEmail(canonicalEmail)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
    }
}
