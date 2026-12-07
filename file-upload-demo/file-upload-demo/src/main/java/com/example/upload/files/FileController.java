package com.example.upload.files;

import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.StoredFile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final S3StorageService storage;

    public FileController(S3StorageService storage) {
        this.storage = storage;
    }

    @GetMapping
    public List<StoredFile> list() {
        return storage.list();
    }
}
