package com.example.upload.multipart;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.upload.storage.S3StorageService;

@WebMvcTest(MultipartUploadController.class)
class MultipartUploadControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    S3StorageService storage;

    @Test
    void uploadsFileToStorage() throws Exception {
        var file = new MockMultipartFile("file", "report.pdf", "application/pdf", new byte[]{1, 2, 3});

        mvc.perform(multipart("/api/uploads/multipart").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.method").value("MULTIPART"))
                .andExpect(jsonPath("$.key").value(org.hamcrest.Matchers.startsWith("multipart/")));

        verify(storage).put(startsWith("multipart/"), any(InputStream.class), eq(3L), eq("application/pdf"));
    }

    @Test
    void emptyFileIsBadRequest() throws Exception {
        var file = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        mvc.perform(multipart("/api/uploads/multipart").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("File is empty"));
    }
}
