package com.example.upload.chunked;

import lombok.extern.slf4j.Slf4j;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.example.upload.chunked.ChunkedDtos.InitRequest;
import com.example.upload.chunked.ChunkedDtos.StatusResponse;
import com.example.upload.config.AppProperties;
import com.example.upload.storage.ObjectKeys;
import com.example.upload.storage.S3StorageService;
import com.example.upload.storage.UploadMethod;
import com.example.upload.storage.UploadResult;
import com.example.upload.web.InvalidUploadException;
import com.example.upload.web.UploadNotFoundException;

/**
 * Custom chunked upload: chunks are staged on local disk, then assembled in order
 * and streamed to S3 as a single object on completion.
 * Sessions live in memory (demo only — not shared across instances, lost on restart).
 */
@Service
@Slf4j
public class ChunkedUploadService {

    private final S3StorageService storage;
    private final Path tempRoot;
    private final Map<String, UploadSession> sessions = new ConcurrentHashMap<>();

    public ChunkedUploadService(S3StorageService storage, AppProperties appProperties) {
        this.storage = storage;
        this.tempRoot = appProperties.chunk().tempDir();
    }

    public String init(InitRequest request) {
        String id = UUID.randomUUID().toString();
        Path dir = tempRoot.resolve(id);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create chunk directory " + dir, e);
        }
        sessions.put(id, new UploadSession(id, request.fileName(), request.fileSize(),
                request.contentType(), request.totalChunks(), dir));
        log.info("Chunked upload started: uploadId={} file={} size={} chunks={}",
                id, request.fileName(), request.fileSize(), request.totalChunks());
        return id;
    }

    /** Stores one chunk. Re-sending the same index overwrites it, so client retries are safe. */
    public void receiveChunk(String uploadId, int index, InputStream body) {
        UploadSession session = get(uploadId);
        if (index < 0 || index >= session.totalChunks) {
            throw new InvalidUploadException(
                    "Chunk index " + index + " out of range 0.." + (session.totalChunks - 1));
        }
        Path target = session.chunkPath(index);
        Path tmp = session.dir.resolve(index + ".part.tmp");
        try {
            Files.copy(body, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store chunk " + index, e);
        }
        session.markReceived(index);
        log.debug("Chunk stored: uploadId={} index={}/{}", uploadId, index + 1, session.totalChunks);
    }

    public StatusResponse status(String uploadId) {
        UploadSession s = get(uploadId);
        return new StatusResponse(s.id, s.fileName, s.totalChunks, s.receivedSorted());
    }

    public UploadResult complete(String uploadId) {
        UploadSession session = get(uploadId);
        if (!session.isComplete()) {
            List<Integer> received = session.receivedSorted();
            List<Integer> missing = IntStream.range(0, session.totalChunks)
                    .filter(i -> !received.contains(i)).boxed().toList();
            throw new InvalidUploadException("Missing chunks: " + missing);
        }
        // Claim the session so a concurrent complete call cannot assemble it twice.
        if (!sessions.remove(uploadId, session)) {
            throw new UploadNotFoundException("Upload " + uploadId + " already completed");
        }
        try {
            List<Path> parts = IntStream.range(0, session.totalChunks).mapToObj(session::chunkPath).toList();
            long total = totalSize(parts);
            if (total != session.fileSize) {
                throw new InvalidUploadException(
                        "Assembled size " + total + " does not match declared size " + session.fileSize);
            }
            String key = ObjectKeys.forUpload(UploadMethod.CHUNKED, session.fileName);
            try (InputStream in = new SequenceInputStream(lazyStreams(parts))) {
                storage.put(key, in, total, session.contentType);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            log.info("Chunked upload completed: uploadId={} key={} size={}", uploadId, key, total);
            return new UploadResult(key, total, UploadMethod.CHUNKED);
        } finally {
            deleteQuietly(session.dir);
        }
    }

    private UploadSession get(String uploadId) {
        UploadSession session = sessions.get(uploadId);
        if (session == null) {
            throw new UploadNotFoundException("Unknown upload id " + uploadId);
        }
        return session;
    }

    private static long totalSize(List<Path> parts) {
        long total = 0;
        for (Path p : parts) {
            try {
                total += Files.size(p);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return total;
    }

    /** Opens each part only when SequenceInputStream reaches it, keeping one file handle open at a time. */
    private static Enumeration<InputStream> lazyStreams(List<Path> parts) {
        var it = parts.iterator();
        return new Enumeration<>() {
            @Override
            public boolean hasMoreElements() {
                return it.hasNext();
            }

            @Override
            public InputStream nextElement() {
                if (!it.hasNext()) {
                    throw new NoSuchElementException();
                }
                try {
                    return Files.newInputStream(it.next());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        };
    }

    private static void deleteQuietly(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            // best effort cleanup
            log.warn("Could not delete chunk directory {}: {}", dir, e.getMessage());
        }
    }
}
