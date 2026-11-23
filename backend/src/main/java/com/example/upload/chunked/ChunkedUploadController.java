package com.example.upload.chunked;

import java.io.InputStream;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.upload.chunked.ChunkedDtos.InitRequest;
import com.example.upload.chunked.ChunkedDtos.InitResponse;
import com.example.upload.chunked.ChunkedDtos.StatusResponse;
import com.example.upload.storage.UploadResult;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/uploads/chunked")
public class ChunkedUploadController {

    private final ChunkedUploadService service;

    public ChunkedUploadController(ChunkedUploadService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public InitResponse init(@Valid @RequestBody InitRequest request) {
        return new InitResponse(service.init(request));
    }

    /** Raw chunk bytes in the request body. */
    @PutMapping(path = "/{uploadId}/chunks/{index}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void chunk(@PathVariable String uploadId, @PathVariable int index, InputStream body) {
        service.receiveChunk(uploadId, index, body);
    }

    @GetMapping("/{uploadId}")
    public StatusResponse status(@PathVariable String uploadId) {
        return service.status(uploadId);
    }

    @PostMapping("/{uploadId}/complete")
    public UploadResult complete(@PathVariable String uploadId) {
        return service.complete(uploadId);
    }
}
