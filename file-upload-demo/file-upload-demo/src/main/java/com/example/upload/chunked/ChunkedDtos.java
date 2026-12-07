package com.example.upload.chunked;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;

public final class ChunkedDtos {

    private ChunkedDtos() {
    }

    public record InitRequest(@NotBlank String fileName,
                              @PositiveOrZero long fileSize,
                              String contentType,
                              @Min(1) int totalChunks) {
    }

    public record InitResponse(String uploadId) {
    }

    public record StatusResponse(String uploadId, String fileName, int totalChunks, List<Integer> receivedChunks) {
    }
}
