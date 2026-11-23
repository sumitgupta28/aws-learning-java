package com.example.upload.web;

/** Unknown chunked upload id or missing object (maps to 404). */
public class UploadNotFoundException extends RuntimeException {
    public UploadNotFoundException(String message) {
        super(message);
    }
}
