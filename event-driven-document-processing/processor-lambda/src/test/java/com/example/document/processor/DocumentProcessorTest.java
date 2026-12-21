package com.example.document.processor;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentProcessorTest {

    @Test
    void createsResizedImageThumbnailAndPreservesProcessedImage() throws Exception {
        final S3Client s3Client = mock(S3Client.class);
        final byte[] image = imageBytes(640, 480);
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(response(image, "image/png"));
        final DocumentProcessor processor = processor(s3Client);

        final ProcessingResult result = processor.process(
                "ingest", "uploads/document-1/photo.png", "document-1", "image/png");

        assertThat(result.processedKey()).isEqualTo("processed/document-1/photo.png");
        assertThat(result.thumbnailKey()).isEqualTo("thumbnails/document-1/thumbnail.png");
        assertThat(result.metadata()).containsEntry("width", "640").containsEntry("thumbnailWidth", "320");
        final ArgumentCaptor<RequestBody> body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3Client, times(2)).putObject(any(PutObjectRequest.class), body.capture());
        assertThat(body.getAllValues().get(1).optionalContentLength().orElse(0L)).isPositive();
    }

    @Test
    void extractsPdfMetadataAndWritesTextSummary() throws Exception {
        final S3Client s3Client = mock(S3Client.class);
        final byte[] pdf = pdfBytes();
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(response(pdf, "application/pdf"));
        final DocumentProcessor processor = processor(s3Client);

        final ProcessingResult result = processor.process(
                "ingest", "uploads/document-1/invoice.pdf", "document-1", "application/pdf");

        assertThat(result.processedKey()).isEqualTo("processed/document-1/invoice-metadata.txt");
        assertThat(result.thumbnailKey()).isNull();
        assertThat(result.metadata()).containsEntry("pageCount", "1")
                .containsEntry("title", "Invoice")
                .containsEntry("processor", "pdfbox");
        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    private static DocumentProcessor processor(final S3Client s3Client) {
        return new DocumentProcessor(
                s3Client,
                "processed",
                Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC));
    }

    private static ResponseInputStream<GetObjectResponse> response(
            final byte[] bytes,
            final String contentType) {
        final GetObjectResponse response = GetObjectResponse.builder().contentType(contentType).build();
        return new ResponseInputStream<>(response, new ByteArrayInputStream(bytes));
    }

    private static byte[] imageBytes(final int width, final int height) throws Exception {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, new Color(x % 255, y % 255, 120).getRGB());
            }
        }
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static byte[] pdfBytes() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            final PDDocumentInformation information = document.getDocumentInformation();
            information.setTitle("Invoice");
            information.setAuthor("Demo");
            final PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 750);
                content.showText("Invoice total: 125.00");
                content.endText();
            }
            document.save(output);
            return output.toByteArray();
        }
    }
}
