package com.example.upload.presigned;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.upload.storage.S3StorageService;

@WebMvcTest(PresignedUrlController.class)
class PresignedUrlControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    S3StorageService storage;

    @Test
    void returnsPresignedUrl() throws Exception {
        when(storage.presignPut(anyString(), eq("image/png")))
                .thenReturn(URI.create("http://localhost:4566/bucket/presigned/x?sig=1").toURL());
        when(storage.presignExpiry()).thenReturn(Duration.ofMinutes(15));

        mvc.perform(post("/api/uploads/presigned").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"cat.png\",\"contentType\":\"image/png\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadUrl").value(startsWith("http://localhost:4566/")))
                .andExpect(jsonPath("$.key").value(startsWith("presigned/")))
                .andExpect(jsonPath("$.contentType").value("image/png"));
    }

    @Test
    void blankFileNameIsBadRequest() throws Exception {
        mvc.perform(post("/api/uploads/presigned").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void confirmReturnsSizeWhenObjectExists() throws Exception {
        when(storage.sizeOf("presigned/abc-cat.png")).thenReturn(Optional.of(42L));

        mvc.perform(post("/api/uploads/presigned/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"presigned/abc-cat.png\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(42));
    }

    @Test
    void confirmIsNotFoundWhenObjectMissing() throws Exception {
        when(storage.sizeOf("presigned/missing")).thenReturn(Optional.empty());

        mvc.perform(post("/api/uploads/presigned/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"presigned/missing\"}"))
                .andExpect(status().isNotFound());
    }
}
