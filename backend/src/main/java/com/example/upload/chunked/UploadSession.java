package com.example.upload.chunked;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory state of one chunked upload. */
final class UploadSession {

    final String id;
    final String fileName;
    final long fileSize;
    final String contentType;
    final int totalChunks;
    final Path dir;
    private final Set<Integer> received = ConcurrentHashMap.newKeySet();

    UploadSession(String id, String fileName, long fileSize, String contentType, int totalChunks, Path dir) {
        this.id = id;
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.contentType = contentType;
        this.totalChunks = totalChunks;
        this.dir = dir;
    }

    void markReceived(int index) {
        received.add(index);
    }

    List<Integer> receivedSorted() {
        return received.stream().sorted().toList();
    }

    boolean isComplete() {
        return received.size() == totalChunks;
    }

    Path chunkPath(int index) {
        return dir.resolve(index + ".part");
    }
}
