package com.example.upload;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadResult;

/** End-to-end: all four upload methods against a throwaway Floci container. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UploadFlowsIT {

    @Container
    static final GenericContainer<?> FLOCI = new GenericContainer<>("floci/floci:latest")
            .withExposedPorts(4566)
            .waitingFor(Wait.forListeningPort());

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.s3.endpoint", () -> "http://" + FLOCI.getHost() + ":" + FLOCI.getMappedPort(4566));
        registry.add("app.s3.bucket", () -> "it-bucket");
    }

    @Autowired
    TestRestTemplate rest;

    @Autowired
    S3StorageService storage;

    @Test
    void multipartUpload() {
        byte[] data = "multipart payload".getBytes(StandardCharsets.UTF_8);
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return "mp.txt";
            }
        });
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        UploadResult result = rest.postForObject("/api/uploads/multipart", new HttpEntity<>(body, headers),
                UploadResult.class);

        assertThat(result.key()).startsWith("multipart/");
        assertThat(storage.sizeOf(result.key())).contains((long) data.length);
    }

    @Test
    void chunkedUpload() {
        String content = "0123456789abcdef"; // 16 bytes, 3 chunks of 6/6/4
        @SuppressWarnings("unchecked")
        Map<String, String> init = rest.postForObject("/api/uploads/chunked/init",
                Map.of("fileName", "ch.txt", "fileSize", 16, "contentType", "text/plain", "totalChunks", 3),
                Map.class);
        String id = init.get("uploadId");

        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        String[] parts = {"012345", "6789ab", "cdef"};
        for (int i = 0; i < parts.length; i++) {
            rest.put("/api/uploads/chunked/{id}/chunks/{i}",
                    new HttpEntity<>(parts[i].getBytes(StandardCharsets.UTF_8), headers), id, i);
        }

        UploadResult result = rest.postForObject("/api/uploads/chunked/{id}/complete", null, UploadResult.class, id);

        assertThat(result.key()).startsWith("chunked/");
        assertThat(result.size()).isEqualTo(16);
        assertThat(storage.sizeOf(result.key())).contains(16L);
    }

    @Test
    void presignedUpload() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, String> presign = rest.postForObject("/api/uploads/presigned",
                Map.of("fileName", "ps.txt", "contentType", "text/plain"), Map.class);

        byte[] data = "direct to s3".getBytes(StandardCharsets.UTF_8);
        HttpResponse<String> put = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(presign.get("uploadUrl")))
                        .header("Content-Type", "text/plain")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(data))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(put.statusCode()).isEqualTo(200);

        UploadResult result = rest.postForObject("/api/uploads/presigned/confirm",
                Map.of("key", presign.get("key")), UploadResult.class);
        assertThat(result.size()).isEqualTo(data.length);
    }

    @Test
    void presignedMultipartUpload() throws Exception {
        int size = 10 * 1024 * 1024 + 3; // one full 10 MB part + a 3-byte last part
        byte[] data = new byte[size];
        Arrays.fill(data, (byte) 'x');

        @SuppressWarnings("unchecked")
        Map<String, Object> init = rest.postForObject("/api/uploads/presigned-multipart/init",
                Map.of("fileName", "big.bin", "contentType", "application/octet-stream", "fileSize", size), Map.class);
        int partSize = ((Number) init.get("partSize")).intValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> partUrls = (List<Map<String, Object>>) init.get("parts");
        assertThat(partUrls).hasSize(2);

        HttpClient http = HttpClient.newHttpClient();
        List<Map<String, Object>> completed = new ArrayList<>();
        for (Map<String, Object> p : partUrls) {
            int n = ((Number) p.get("partNumber")).intValue();
            int start = (n - 1) * partSize;
            int end = Math.min(start + partSize, size);
            HttpResponse<String> put = http.send(
                    HttpRequest.newBuilder(URI.create((String) p.get("url")))
                            .PUT(HttpRequest.BodyPublishers.ofByteArray(data, start, end - start))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(put.statusCode()).isEqualTo(200);
            String eTag = put.headers().firstValue("ETag").orElseThrow();
            completed.add(Map.of("partNumber", n, "eTag", eTag));
        }

        UploadResult result = rest.postForObject("/api/uploads/presigned-multipart/complete",
                Map.of("key", init.get("key"), "uploadId", init.get("uploadId"), "parts", completed),
                UploadResult.class);

        assertThat(result.key()).startsWith("presigned-multipart/");
        assertThat(result.size()).isEqualTo(size);
        assertThat(storage.sizeOf(result.key())).contains((long) size);
    }
}
