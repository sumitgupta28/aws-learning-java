package com.example.cdn.controller;

import com.example.cdn.dto.ApiDtos;
import com.example.cdn.service.ImageService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** REST endpoints for presigned uploads and CDN image registration. */
@Slf4j
@RestController
@RequestMapping("/api")
public class ImageController {
    private final ImageService imageService;

    /**
     * Creates a controller backed by the image service.
     * @param imageService image and presigner application service
     */
    public ImageController(ImageService imageService) {
        this.imageService = imageService;
    }

    /**
     * Generates a short-lived S3 PUT upload URL.
     * @param request original filename and MIME type
     * @return upload URL and generated object key
     */
    @PostMapping("/presigned-upload")
    public ResponseEntity<ApiDtos.PresignedUploadResponse> presignedUpload(
            @Valid @RequestBody ApiDtos.PresignedUploadRequest request) {
        log.debug("Creating presigned upload filename={} contentType={}", request.filename(), request.contentType());
        return ResponseEntity.ok(imageService.createPresignedUpload(request));
    }

    /**
     * Registers an uploaded S3 object for CDN delivery.
     * @param request title and S3 key
     * @return saved image record
     */
    @PostMapping("/images")
    public ResponseEntity<ApiDtos.ImageRecord> registerImage(
            @Valid @RequestBody ApiDtos.RegisterImageRequest request) {
        log.debug("Registering uploaded image title={} key={}", request.title(), request.key());
        return ResponseEntity.ok(imageService.registerImage(request));
    }

    /**
     * Lists all registered images.
     * @return image records with CDN URLs
     */
    @GetMapping("/images")
    public ResponseEntity<List<ApiDtos.ImageRecord>> findAll() {
        List<ApiDtos.ImageRecord> images = imageService.findAll();
        log.debug("Returning {} registered images", images.size());
        return ResponseEntity.ok(images);
    }
}
