package com.example.upload.web;

/** Client sent an upload request that cannot be fulfilled (maps to 400). */
public class InvalidUploadException extends RuntimeException {
    public InvalidUploadException(String message) {
        super(message);
    }
}
