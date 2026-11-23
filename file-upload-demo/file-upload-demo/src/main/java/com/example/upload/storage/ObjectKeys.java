package com.example.upload.storage;

import java.util.UUID;

public final class ObjectKeys {

    private ObjectKeys() {
    }

    /** Builds {@code <method>/<uuid>-<sanitized file name>}. */
    public static String forUpload(UploadMethod method, String originalName) {
        return method.prefix() + "/" + UUID.randomUUID() + "-" + sanitize(originalName);
    }

    static String sanitize(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        // Drop any client-side path, keep a safe character set.
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        return cleaned.isBlank() ? "file" : cleaned;
    }
}
