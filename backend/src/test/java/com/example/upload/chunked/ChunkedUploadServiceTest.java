package com.example.upload.chunked;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.example.upload.chunked.ChunkedDtos.InitRequest;
import com.example.upload.config.AppProperties;
import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadMethod;
import com.example.upload.storage.UploadResult;
import com.example.upload.web.InvalidUploadException;
import com.example.upload.web.UploadNotFoundException;

class ChunkedUploadServiceTest {

    @TempDir
    Path tempDir;

    private S3StorageService storage;
    private ChunkedUploadService service;
    private final AtomicReference<String> uploadedContent = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        storage = mock(S3StorageService.class);
        doAnswer(inv -> {
            InputStream in = inv.getArgument(1);
            uploadedContent.set(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            return null;
        }).when(storage).put(anyString(), any(InputStream.class), anyLong(), any());
        service = new ChunkedUploadService(storage, new AppProperties(null, new AppProperties.Chunk(tempDir)));
    }

    @Test
    void assemblesChunksInIndexOrderRegardlessOfArrivalOrder() {
        String id = service.init(new InitRequest("hello.txt", 11, "text/plain", 3));

        service.receiveChunk(id, 2, stream("rld"));
        service.receiveChunk(id, 0, stream("hell"));
        service.receiveChunk(id, 1, stream("o wo"));

        UploadResult result = service.complete(id);

        assertThat(uploadedContent.get()).isEqualTo("hello world");
        assertThat(result.size()).isEqualTo(11);
        assertThat(result.method()).isEqualTo(UploadMethod.CHUNKED);
        assertThat(result.key()).startsWith("chunked/").endsWith("-hello.txt");
        verify(storage).put(eq(result.key()), any(InputStream.class), eq(11L), eq("text/plain"));
        assertThat(Files.exists(tempDir.resolve(id))).isFalse();
    }

    @Test
    void resendingChunkOverwritesPreviousData() {
        String id = service.init(new InitRequest("a.txt", 2, null, 2));
        service.receiveChunk(id, 0, stream("x"));
        service.receiveChunk(id, 0, stream("a"));
        service.receiveChunk(id, 1, stream("b"));

        service.complete(id);

        assertThat(uploadedContent.get()).isEqualTo("ab");
    }

    @Test
    void completeFailsWhenChunksMissing() {
        String id = service.init(new InitRequest("a.txt", 3, null, 3));
        service.receiveChunk(id, 1, stream("b"));

        assertThatThrownBy(() -> service.complete(id))
                .isInstanceOf(InvalidUploadException.class)
                .hasMessageContaining("[0, 2]");
        verify(storage, never()).put(anyString(), any(), anyLong(), any());
        assertThat(service.status(id).receivedChunks()).containsExactly(1);
    }

    @Test
    void completeFailsWhenSizeDoesNotMatchDeclared() {
        String id = service.init(new InitRequest("a.txt", 100, null, 1));
        service.receiveChunk(id, 0, stream("short"));

        assertThatThrownBy(() -> service.complete(id)).isInstanceOf(InvalidUploadException.class);
    }

    @Test
    void rejectsOutOfRangeIndex() {
        String id = service.init(new InitRequest("a.txt", 1, null, 1));

        assertThatThrownBy(() -> service.receiveChunk(id, 1, stream("x")))
                .isInstanceOf(InvalidUploadException.class);
    }

    @Test
    void unknownUploadIdIsNotFound() {
        assertThatThrownBy(() -> service.status("nope")).isInstanceOf(UploadNotFoundException.class);
        assertThatThrownBy(() -> service.receiveChunk("nope", 0, stream("x")))
                .isInstanceOf(UploadNotFoundException.class);
    }

    private static InputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }
}
