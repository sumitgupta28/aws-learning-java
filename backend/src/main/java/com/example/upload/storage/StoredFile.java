package com.example.upload.storage;

import java.time.Instant;

public record StoredFile(String key, long size, Instant lastModified) {
}
