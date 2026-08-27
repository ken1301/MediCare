package com.medicare.backend.features.media.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.media.dto.response.MediaUploadResponse;
import com.medicare.backend.features.media.service.MediaPurgeService;
import com.medicare.backend.features.media.service.MediaService;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;

@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

    private final MediaService mediaService;
    private final MediaPurgeService mediaPurgeService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<MediaUploadResponse> uploadImage(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "category", required = false) String category) {
        return ApiResponse.success("Tải ảnh lên thành công", mediaService.uploadImage(file, category));
    }

    @GetMapping("/files/**")
    public ResponseEntity<Resource> downloadPrivateMedia(HttpServletRequest request) {
        String marker = "/media/files/";
        String uri = request.getRequestURI();
        int markerIndex = uri.indexOf(marker);
        if (markerIndex < 0 || markerIndex != uri.lastIndexOf(marker)) {
            throw BadRequestException.internal("Invalid media path");
        }
        Resource resource = mediaService.loadAuthorizedFile(uri.substring(markerIndex + marker.length()));
        return ResponseEntity.ok()
                .contentType(resolveContentType(resource))
                .body(resource);
    }

    @DeleteMapping("/files/**")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> purgeMediaFile(HttpServletRequest request) {
        String marker = "/media/files/";
        String uri = request.getRequestURI();
        int firstIndex = uri.indexOf(marker);
        if (firstIndex < 0) {
            throw BadRequestException.internal("Invalid media path");
        }
        int lastIndex = uri.lastIndexOf(marker);
        if (firstIndex != lastIndex) {
            throw BadRequestException.internal("Invalid media path");
        }
        String relativePath = uri.substring(firstIndex + marker.length());
        mediaPurgeService.requestPurge(relativePath);
        return ApiResponse.success("Yêu cầu xóa tệp đã được tiếp nhận", null);
    }

    private MediaType resolveContentType(Resource resource) {
        try {
            String contentType = Files.probeContentType(resource.getFile().toPath());
            return contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        } catch (IOException | InvalidMediaTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
