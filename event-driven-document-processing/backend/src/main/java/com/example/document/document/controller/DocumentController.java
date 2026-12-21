package com.example.document.document.controller;

import com.example.document.document.dto.DocumentDetailResponse;
import com.example.document.document.dto.DocumentResponse;
import com.example.document.document.dto.UploadUrlRequest;
import com.example.document.document.dto.UploadUrlResponse;
import com.example.document.document.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Exposes document upload and lifecycle endpoints.
 */
@Tag(name = "Documents", description = "Direct document upload and processing status")
@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    /**
     * Creates the controller.
     *
     * @param documentService document business service
     */
    public DocumentController(final DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * Creates a pending document and presigned direct-upload URL.
     *
     * @param request file metadata
     * @return presigned upload details
     */
    @Operation(summary = "Create a presigned S3 upload URL")
    @ApiResponse(responseCode = "201", description = "Pending document and upload URL created")
    @PostMapping("/upload-url")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadUrlResponse createUploadUrl(@Valid @RequestBody final UploadUrlRequest request) {
        return documentService.createUploadUrl(request);
    }

    /**
     * Lists all known documents.
     *
     * @return newest-first document statuses
     */
    @Operation(summary = "List document processing states")
    @GetMapping
    public List<DocumentResponse> findAll() {
        return documentService.findAll();
    }

    /**
     * Retrieves one document with temporary asset URLs.
     *
     * @param id document identifier
     * @return document detail
     */
    @Operation(summary = "Retrieve document details and download URLs")
    @ApiResponse(responseCode = "404", description = "Document not found")
    @GetMapping("/{id}")
    public DocumentDetailResponse findById(@PathVariable final String id) {
        return documentService.findById(id);
    }

    /**
     * Deletes a document record and its S3 assets.
     *
     * @param id document identifier
     */
    @Operation(summary = "Delete a document and its stored objects")
    @ApiResponse(responseCode = "204", description = "Document deleted")
    @ApiResponse(responseCode = "404", description = "Document not found")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable final String id) {
        documentService.delete(id);
    }
}
