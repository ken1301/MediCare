package com.carenest.backend.features.auth.support;

import java.util.Locale;

public final class EmailCanonicalizer {
    private EmailCanonicalizer() {}

    public static String canonicalize(String email) {
        if (email == null) return null;
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
