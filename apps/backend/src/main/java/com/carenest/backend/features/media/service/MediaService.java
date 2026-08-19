package com.carenest.backend.features.media.service;

import com.carenest.backend.features.media.dto.response.MediaUploadResponse;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;

public interface MediaService {
    MediaUploadResponse uploadImage(MultipartFile file, String category);

    Resource loadAuthorizedFile(String relativePath);

    String canonicalizeVerificationDocumentUrl(String documentUrl, Long ownerId);
}
