package com.example.document.document.controller;

import com.example.document.document.domain.DocumentStatus;
import com.example.document.document.dto.DocumentResponse;
import com.example.document.document.dto.UploadUrlResponse;
import com.example.document.document.exception.DocumentNotFoundException;
import com.example.document.document.service.DocumentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocumentService documentService;

    @Test
    void createsUploadUrl() throws Exception {
        when(documentService.createUploadUrl(any())).thenReturn(new UploadUrlResponse(
                "document-1",
                "uploads/document-1/invoice.pdf",
                "http://localhost:4566/upload",
                Instant.parse("2026-12-20T12:15:00Z")));

        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"fileName":"invoice.pdf","contentType":"application/pdf","sizeBytes":2048}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentId").value("document-1"))
                .andExpect(jsonPath("$.uploadUrl").value("http://localhost:4566/upload"));
    }

    @Test
    void rejectsMissingUploadMetadata() throws Exception {
        mockMvc.perform(post("/api/v1/documents/upload-url")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void listsDocuments() throws Exception {
        when(documentService.findAll()).thenReturn(List.of(new DocumentResponse(
                "document-1", "invoice.pdf", "application/pdf", 2048L,
                DocumentStatus.PENDING, null, null, Map.of(), null,
                Instant.parse("2026-12-20T12:00:00Z"),
                Instant.parse("2026-12-20T12:00:00Z"))));

        mockMvc.perform(get("/api/v1/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void mapsMissingDocumentToProblemDetail() throws Exception {
        when(documentService.findById("missing")).thenThrow(new DocumentNotFoundException("missing"));

        mockMvc.perform(get("/api/v1/documents/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Document not found"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/v1/documents/document-1"))
                .andExpect(status().isNoContent());
    }
}
