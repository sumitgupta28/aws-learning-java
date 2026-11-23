package com.example.upload.storage;

public enum UploadMethod {
    MULTIPART("multipart"),
    CHUNKED("chunked"),
    PRESIGNED("presigned"),
    PRESIGNED_MULTIPART("presigned-multipart");

    private final String prefix;

    UploadMethod(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}
