package com.example.upload.storage;

import java.io.InputStream;
import java.net.URL;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.upload.config.AppProperties;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Service
public class S3StorageService {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final AppProperties.S3 props;

    public S3StorageService(S3Client s3, S3Presigner presigner, AppProperties appProperties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.props = appProperties.s3();
    }

    /** Streams {@code length} bytes from {@code in} into the bucket under {@code key}. */
    public void put(String key, InputStream in, long length, String contentType) {
        s3.putObject(b -> b.bucket(props.bucket()).key(key).contentType(contentTypeOrDefault(contentType)),
                RequestBody.fromInputStream(in, length));
    }

    public List<StoredFile> list() {
        return s3.listObjectsV2Paginator(b -> b.bucket(props.bucket())).contents().stream()
                .map(o -> new StoredFile(o.key(), o.size(), o.lastModified()))
                .sorted(Comparator.comparing(StoredFile::lastModified).reversed())
                .toList();
    }

    /** Pre-signed PUT URL; the client must send the same Content-Type header. */
    public URL presignPut(String key, String contentType) {
        return presigner.presignPutObject(p -> p
                .signatureDuration(props.presignExpiry())
                .putObjectRequest(o -> o.bucket(props.bucket()).key(key).contentType(contentTypeOrDefault(contentType))))
                .url();
    }

    /** Starts an S3 multipart upload and returns its upload id. */
    public String createMultipartUpload(String key, String contentType) {
        return s3.createMultipartUpload(b -> b.bucket(props.bucket()).key(key)
                .contentType(contentTypeOrDefault(contentType))).uploadId();
    }

    /** Pre-signed PUT URL for one part of a multipart upload. The response carries the part's ETag header. */
    public URL presignUploadPart(String key, String uploadId, int partNumber) {
        return presigner.presignUploadPart(p -> p
                .signatureDuration(props.presignExpiry())
                .uploadPartRequest(u -> u.bucket(props.bucket()).key(key).uploadId(uploadId).partNumber(partNumber)))
                .url();
    }

    /** Stitches the uploaded parts into the final object. Parts must be in ascending part-number order. */
    public void completeMultipartUpload(String key, String uploadId, List<CompletedPart> parts) {
        s3.completeMultipartUpload(b -> b.bucket(props.bucket()).key(key).uploadId(uploadId)
                .multipartUpload(m -> m.parts(parts)));
    }

    /** Discards an unfinished multipart upload and any parts already stored. */
    public void abortMultipartUpload(String key, String uploadId) {
        s3.abortMultipartUpload(b -> b.bucket(props.bucket()).key(key).uploadId(uploadId));
    }

    /** Size of the object if present. */
    public Optional<Long> sizeOf(String key) {
        try {
            HeadObjectResponse head = s3.headObject(b -> b.bucket(props.bucket()).key(key));
            return Optional.of(head.contentLength());
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    public java.time.Duration presignExpiry() {
        return props.presignExpiry();
    }

    static String contentTypeOrDefault(String contentType) {
        return (contentType == null || contentType.isBlank()) ? "application/octet-stream" : contentType;
    }
}
