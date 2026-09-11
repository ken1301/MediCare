package com.medicare.backend.core.security;

import com.medicare.backend.core.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class AuthenticationContext {

    private AuthenticationContext() {
    }

    public static String requireName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String name = authentication != null ? authentication.getName() : null;
        if (authentication == null || !authentication.isAuthenticated()
                || name == null || name.isBlank() || "anonymousUser".equals(name)) {
            throw new UnauthorizedException();
        }
        return name;
    }
}
