package com.medicare.backend.features.auth.service;

import com.medicare.backend.features.auth.dto.request.DeleteAccountRequest;

public interface AccountDeletionService {
    void deleteCurrentUser(DeleteAccountRequest request);
}
