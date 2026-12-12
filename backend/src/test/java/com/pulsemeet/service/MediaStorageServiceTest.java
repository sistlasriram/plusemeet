package com.pulsemeet.service;

import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.dto.media.PresignUploadRequest;
import com.pulsemeet.dto.media.PresignUploadResponse;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.security.MagicByteMimeDetector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.*;

class MediaStorageServiceTest {

    @TempDir
    Path tempDir;

    private MediaStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new MediaStorageService(
                "local",
                tempDir.toString(),
                1024 * 1024,
                300,
                "",
                "",
                "",
                "test-jwt-secret-key-must-be-at-least-32-bytes-long",
                new MagicByteMimeDetector(),
                new StubVirusScanService(),
                new InputSanitizer(),
                org.mockito.Mockito.mock(GridFsTemplate.class)
        );
    }

    @Test
    void presignAndStore_savesValidPngAndServesSignedFile() {
        PresignUploadResponse presign = storageService.createPresignedUpload(
                "u1", new PresignUploadRequest("avatar.png", "image/png", 100));

        assertThat(presign.provider()).isEqualTo("local");
        String sig = extractParam(presign.uploadUrl(), "sig");
        long exp = Long.parseLong(extractParam(presign.uploadUrl(), "exp"));

        byte[] pngBytes = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};
        AttachmentDto att = storageService.storePresignedUpload(
                presign.fileId(), "u1", exp, sig, "avatar.png", pngBytes, null);

        assertThat(att.mimeType()).isEqualTo("image/png");
        assertThat(att.url()).startsWith("/api/media/files/" + presign.fileId());

        String readSig = extractParam(att.url(), "sig");
        long readExp = Long.parseLong(extractParam(att.url(), "exp"));
        MediaStorageService.LoadedFile loaded = storageService.loadSignedFile(
                presign.fileId(), readExp, readSig, "avatar.png");
        assertThat(loaded.inlineSafe()).isTrue();
        assertThat(loaded.mimeType()).isEqualTo("image/png");
    }

    @Test
    void storePresignedUpload_rejectsBadSignatureAndEicarAndExe() {
        PresignUploadResponse presign = storageService.createPresignedUpload(
                "u1", new PresignUploadRequest("doc.txt", "text/plain", 100));
        String sig = extractParam(presign.uploadUrl(), "sig");
        long exp = Long.parseLong(extractParam(presign.uploadUrl(), "exp"));

        assertThatThrownBy(() -> storageService.storePresignedUpload(
                presign.fileId(), "u1", exp, "tampered", "doc.txt", "hello".getBytes(), null))
                .isInstanceOf(ForbiddenException.class);

        byte[] eicar = "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*"
                .getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> storageService.storePresignedUpload(
                presign.fileId(), "u1", exp, sig, "eicar.txt", eicar, null))
                .isInstanceOf(BadRequestException.class);

        byte[] exe = new byte[]{'M', 'Z', 0x01, 0x02};
        assertThatThrownBy(() -> storageService.storePresignedUpload(
                presign.fileId(), "u1", exp, sig, "spoofed.png", exe, null))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> storageService.createPresignedUpload(
                "u1", new PresignUploadRequest("huge.bin", "application/pdf", 5_000_000)))
                .isInstanceOf(BadRequestException.class);

        assertThat(Instant.ofEpochSecond(exp)).isAfter(Instant.now());
    }

    private String extractParam(String url, String key) {
        String query = url.substring(url.indexOf('?') + 1);
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv[0].equals(key)) {
                return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
            }
        }
        throw new AssertionError("Missing query param " + key);
    }
}
