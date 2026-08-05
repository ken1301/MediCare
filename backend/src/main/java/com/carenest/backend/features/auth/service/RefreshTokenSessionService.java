package com.carenest.backend.features.auth.service;

import com.carenest.backend.features.auth.entity.User;

public interface RefreshTokenSessionService {

    String issue(User user);

    boolean consume(User user, String refreshToken);

    void revokeAll(User user);
}
