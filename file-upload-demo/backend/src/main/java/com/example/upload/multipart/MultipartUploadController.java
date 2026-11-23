package com.example.upload.multipart;

import lombok.extern.slf4j.Slf4j;
import java.io.IOException;
import java.io.InputStream;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.upload.storage.ObjectKeys;
import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadMethod;
import com.example.upload.storage.UploadResult;
import com.example.upload.web.InvalidUploadException;

@RestController
@RequestMapping("/api/uploads/multipart")
@Slf4j
public class MultipartUploadController {

    private final S3StorageService storage;

    public MultipartUploadController(S3StorageService storage) {
        this.storage = storage;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResult upload(@RequestPart("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new InvalidUploadException("File is empty");
        }
        String key = ObjectKeys.forUpload(UploadMethod.MULTIPART, file.getOriginalFilename());
        log.debug("Multipart upload received: name={} size={} contentType={}",
                file.getOriginalFilename(), file.getSize(), file.getContentType());
        try (InputStream in = file.getInputStream()) {
            storage.put(key, in, file.getSize(), file.getContentType());
        }
        log.info("Multipart upload stored: key={} size={}", key, file.getSize());
        return new UploadResult(key, file.getSize(), UploadMethod.MULTIPART);
    }
}
