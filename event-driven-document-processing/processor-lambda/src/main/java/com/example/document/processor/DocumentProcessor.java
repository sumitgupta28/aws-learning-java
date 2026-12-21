package com.example.document.processor;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.text.PDFTextStripper;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Downloads and transforms S3 objects into processed assets and metadata.
 */
public class DocumentProcessor {

    private static final int THUMBNAIL_MAX_EDGE = 320;

    private final S3Client s3Client;
    private final String processedBucket;
    private final Clock clock;

    /**
     * Creates the object processor.
     *
     * @param s3Client S3 client
     * @param processedBucket output bucket
     * @param clock application clock
     */
    public DocumentProcessor(final S3Client s3Client, final String processedBucket, final Clock clock) {
        this.s3Client = Objects.requireNonNull(s3Client);
        this.processedBucket = Objects.requireNonNull(processedBucket);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Processes an image or PDF from S3.
     *
     * @param ingestBucket source bucket
     * @param ingestKey source object key
     * @param documentId document partition key
     * @param contentType persisted MIME type
     * @return generated object keys and metadata
     * @throws Exception when reading or transforming the object fails
     */
    public ProcessingResult process(
            final String ingestBucket,
            final String ingestKey,
            final String documentId,
            final String contentType) throws Exception {
        try (ResponseInputStream<GetObjectResponse> object = s3Client.getObject(
                GetObjectRequest.builder().bucket(ingestBucket).key(ingestKey).build())) {
            final byte[] bytes = object.readAllBytes();
            final String effectiveContentType = contentType == null || contentType.isBlank()
                    ? object.response().contentType()
                    : contentType;
            return switch (effectiveContentType) {
                case "image/png", "image/jpeg" -> processImage(documentId, ingestKey, bytes, effectiveContentType);
                case "application/pdf" -> processPdf(documentId, ingestKey, bytes);
                default -> throw new IllegalArgumentException("Unsupported content type " + effectiveContentType);
            };
        }
    }

    private ProcessingResult processImage(
            final String documentId,
            final String ingestKey,
            final byte[] bytes,
            final String contentType) throws Exception {
        final BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) {
            throw new IllegalArgumentException("The uploaded image could not be decoded");
        }
        final String fileName = fileName(ingestKey);
        final String processedKey = "processed/" + documentId + "/" + fileName;
        putObject(processedKey, contentType, bytes);

        final BufferedImage thumbnail = resize(image);
        final ByteArrayOutputStream thumbnailBytes = new ByteArrayOutputStream();
        if (!ImageIO.write(thumbnail, "png", thumbnailBytes)) {
            throw new IllegalStateException("PNG thumbnail writer is unavailable");
        }
        final String thumbnailKey = "thumbnails/" + documentId + "/thumbnail.png";
        putObject(thumbnailKey, "image/png", thumbnailBytes.toByteArray());
        return new ProcessingResult(processedKey, thumbnailKey, Map.of(
                "width", String.valueOf(image.getWidth()),
                "height", String.valueOf(image.getHeight()),
                "thumbnailWidth", String.valueOf(thumbnail.getWidth()),
                "thumbnailHeight", String.valueOf(thumbnail.getHeight()),
                "processor", "java-imageio",
                "processedAt", clock.instant().toString()));
    }

    private ProcessingResult processPdf(
            final String documentId,
            final String ingestKey,
            final byte[] bytes) throws Exception {
        final Map<String, String> metadata = new LinkedHashMap<>();
        String summary;
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            if (pdf.isEncrypted()) {
                throw new IllegalArgumentException("Encrypted PDFs are not supported");
            }
            final PDDocumentInformation information = pdf.getDocumentInformation();
            final PDFTextStripper stripper = new PDFTextStripper();
            final String text = stripper.getText(pdf);
            metadata.put("pageCount", String.valueOf(pdf.getNumberOfPages()));
            metadata.put("title", safeInformation(information.getTitle()));
            metadata.put("author", safeInformation(information.getAuthor()));
            metadata.put("subject", safeInformation(information.getSubject()));
            metadata.put("textCharacters", String.valueOf(text.length()));
            metadata.put("processor", "pdfbox");
            metadata.put("processedAt", clock.instant().toString());
            summary = text.strip();
            if (summary.length() > 1000) {
                summary = summary.substring(0, 1000);
            }
        }
        final String output = metadata.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .reduce((first, second) -> first + System.lineSeparator() + second)
                .orElse("") + System.lineSeparator() + System.lineSeparator() + summary;
        final String processedKey = "processed/" + documentId + "/"
                + stripExtension(fileName(ingestKey)) + "-metadata.txt";
        putObject(processedKey, "text/plain; charset=utf-8", output.getBytes(StandardCharsets.UTF_8));
        return new ProcessingResult(processedKey, null, metadata);
    }

    private void putObject(final String key, final String contentType, final byte[] bytes) {
        s3Client.putObject(PutObjectRequest.builder()
                .bucket(processedBucket)
                .key(key)
                .contentType(contentType)
                .contentLength((long) bytes.length)
                .build(), RequestBody.fromBytes(bytes));
    }

    private static BufferedImage resize(final BufferedImage original) {
        final double scale = Math.min(1.0,
                (double) THUMBNAIL_MAX_EDGE / Math.max(original.getWidth(), original.getHeight()));
        final int width = Math.max(1, (int) Math.round(original.getWidth() * scale));
        final int height = Math.max(1, (int) Math.round(original.getHeight() * scale));
        final BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(original, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }

    private static String safeInformation(final String value) {
        return value == null || value.isBlank() ? "" : value.replace('\n', ' ').replace('\r', ' ');
    }

    private static String fileName(final String key) {
        return key.substring(key.lastIndexOf('/') + 1);
    }

    private static String stripExtension(final String fileName) {
        final int extension = fileName.lastIndexOf('.');
        return extension > 0 ? fileName.substring(0, extension) : fileName;
    }
}
