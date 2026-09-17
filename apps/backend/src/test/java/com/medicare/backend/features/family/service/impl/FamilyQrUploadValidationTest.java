package com.medicare.backend.features.family.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FamilyQrUploadValidationTest {

    @Test
    void rejectsQrUploadAboveDedicatedSizeLimit() {
        MockMultipartFile oversized = new MockMultipartFile(
                "image",
                "family-qr.png",
                "image/png",
                new byte[2 * 1024 * 1024 + 1]
        );

        assertThrows(BadRequestException.class,
                () -> FamilyServiceImpl.validateQrUploadSize(oversized));
    }

    @Test
    void acceptsNonEmptyQrUploadWithinDedicatedSizeLimit() {
        MockMultipartFile image = new MockMultipartFile(
                "image",
                "family-qr.png",
                "image/png",
                new byte[] {1, 2, 3}
        );

        assertDoesNotThrow(() -> FamilyServiceImpl.validateQrUploadSize(image));
    }
}
