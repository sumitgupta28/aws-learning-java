package com.example.cdn.dto;

import jakarta.validation.constraints.NotBlank;

/** API request and response record types. */
public final class ApiDtos {
    private ApiDtos() {}

    /** Request used to generate an upload URL. */
    public record PresignedUploadRequest(
            @NotBlank(message = "filename is required") String filename,
            @NotBlank(message = "contentType is required") String contentType) {}

    /** Result containing a unique S3 key and short-lived PUT URL. */
    public record PresignedUploadResponse(String uploadUrl, String key) {}

    /** Request used to register an uploaded image. */
    public record RegisterImageRequest(
            @NotBlank(message = "key is required") String key,
            @NotBlank(message = "title is required") String title) {}

    /** Saved image record returned by the API. */
    public record ImageRecord(String id, String title, String key, String cdnUrl) {}
}
