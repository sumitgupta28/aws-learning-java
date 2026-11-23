package com.example.upload.presignedmultipart;

import static com.example.upload.presignedmultipart.PresignedMultipartController.MB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.upload.storage.S3StorageService;

import software.amazon.awssdk.services.s3.model.CompletedPart;

@WebMvcTest(PresignedMultipartController.class)
class PresignedMultipartControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    S3StorageService storage;

    @Test
    void initReturnsOneUrlPerPart() throws Exception {
        when(storage.createMultipartUpload(anyString(), eq("video/mp4"))).thenReturn("up-1");
        when(storage.presignUploadPart(anyString(), eq("up-1"), anyInt()))
                .thenReturn(URI.create("http://localhost:4566/bucket/part?sig=1").toURL());
        when(storage.presignExpiry()).thenReturn(Duration.ofMinutes(15));

        long size = 25 * MB; // 10 + 10 + 5 MB
        mvc.perform(post("/api/uploads/presigned-multipart/init").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"movie.mp4\",\"contentType\":\"video/mp4\",\"fileSize\":" + size + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadId").value("up-1"))
                .andExpect(jsonPath("$.key").value(startsWith("presigned-multipart/")))
                .andExpect(jsonPath("$.partSize").value(10 * MB))
                .andExpect(jsonPath("$.parts.length()").value(3))
                .andExpect(jsonPath("$.parts[2].partNumber").value(3));
    }

    @Test
    void initRequiresFileSize() throws Exception {
        mvc.perform(post("/api/uploads/presigned-multipart/init").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"movie.mp4\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void completeSortsPartsAndReturnsSize() throws Exception {
        String key = "presigned-multipart/abc-movie.mp4";
        when(storage.sizeOf(key)).thenReturn(Optional.of(123L));

        mvc.perform(post("/api/uploads/presigned-multipart/complete").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"key":"%s","uploadId":"up-1",
                                 "parts":[{"partNumber":2,"eTag":"\\"b\\""},{"partNumber":1,"eTag":"\\"a\\""}]}
                                """.formatted(key)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(123))
                .andExpect(jsonPath("$.method").value("PRESIGNED_MULTIPART"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<CompletedPart>> parts = ArgumentCaptor.forClass(List.class);
        verify(storage).completeMultipartUpload(eq(key), eq("up-1"), parts.capture());
        assertThat(parts.getValue()).extracting(CompletedPart::partNumber).containsExactly(1, 2);
    }

    @Test
    void completeRejectsForeignKey() throws Exception {
        mvc.perform(post("/api/uploads/presigned-multipart/complete").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"multipart/x\",\"uploadId\":\"u\",\"parts\":[{\"partNumber\":1,\"eTag\":\"e\"}]}"))
                .andExpect(status().isBadRequest());
        verify(storage, never()).completeMultipartUpload(anyString(), anyString(), org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void abortIsNoContent() throws Exception {
        mvc.perform(post("/api/uploads/presigned-multipart/abort").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"presigned-multipart/abc\",\"uploadId\":\"up-1\"}"))
                .andExpect(status().isNoContent());
        verify(storage).abortMultipartUpload("presigned-multipart/abc", "up-1");
    }

    @Test
    void partSizeStaysWithinPartLimit() {
        assertThat(PresignedMultipartController.partSizeFor(0)).isEqualTo(10 * MB);
        assertThat(PresignedMultipartController.partCountFor(0, 10 * MB)).isEqualTo(1);

        long file = 2_930_000_000L; // ~2.73 GiB, the failing mp4
        assertThat(PresignedMultipartController.partSizeFor(file)).isEqualTo(10 * MB);
        assertThat(PresignedMultipartController.partCountFor(file, 10 * MB)).isEqualTo(280);

        long huge = 4L * 1024 * 1024 * MB; // 4 TiB needs parts bigger than 10 MB
        long part = PresignedMultipartController.partSizeFor(huge);
        assertThat(PresignedMultipartController.partCountFor(huge, part)).isLessThanOrEqualTo(10_000);
    }
}
