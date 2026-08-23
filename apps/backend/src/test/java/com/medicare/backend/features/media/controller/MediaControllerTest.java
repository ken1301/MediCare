package com.medicare.backend.features.media.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.media.service.MediaPurgeService;
import com.medicare.backend.features.media.service.MediaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaControllerTest {

    @Mock
    private MediaService mediaService;

    @Mock
    private MediaPurgeService mediaPurgeService;

    @InjectMocks
    private MediaController mediaController;

    @Test
    void downloadPrivateMedia_duplicateMarkerThrowsBadRequestException() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/media/files/articles/2026/08/file.png/media/files/extra");

        assertThrows(BadRequestException.class, () -> mediaController.downloadPrivateMedia(request));
        verifyNoInteractions(mediaService);
    }

    @Test
    void purgeMediaFile_missingMarkerThrowsBadRequestException() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/media/invalid-marker/something.png");

        assertThrows(BadRequestException.class, () -> mediaController.purgeMediaFile(request));
        verifyNoInteractions(mediaPurgeService);
    }

    @Test
    void purgeMediaFile_duplicateMarkerThrowsBadRequestException() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/media/files/doctor-verifications/42/file.png/media/files/extra");

        assertThrows(BadRequestException.class, () -> mediaController.purgeMediaFile(request));
        verifyNoInteractions(mediaPurgeService);
    }

    @Test
    void purgeMediaFile_validMarkerReturnsAcceptedAndCallsService() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String relativePath = "doctor-verifications/42/2026/08/550e8400-e29b-41d4-a716-446655440000.png";
        request.setRequestURI("/media/files/" + relativePath);

        ApiResponse<Void> response = mediaController.purgeMediaFile(request);

        assertNotNull(response);
        assertEquals("Yêu cầu xóa tệp đã được tiếp nhận", response.getMessage());
        assertNull(response.getData());
        verify(mediaPurgeService).requestPurge(relativePath);
    }
}
