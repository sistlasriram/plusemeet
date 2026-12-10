package com.pulsemeet.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class MagicByteMimeDetectorTest {

    private final MagicByteMimeDetector detector = new MagicByteMimeDetector();

    @Test
    void detectsAllowedMediaAndRejectsExecutablesAndHtml() {
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        assertThat(detector.detect(png, "photo.png")).isEqualTo("image/png");
        assertThat(detector.isAllowedMimeType("image/png")).isTrue();

        byte[] pdf = "%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII);
        assertThat(detector.detect(pdf, "doc.pdf")).isEqualTo("application/pdf");
        assertThat(detector.isAllowedMimeType("application/pdf")).isTrue();

        byte[] exe = new byte[]{'M', 'Z', 0x00, 0x01};
        assertThat(detector.detect(exe, "fake.png")).isEqualTo("application/x-msdownload");
        assertThat(detector.isAllowedMimeType("application/x-msdownload")).isFalse();

        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThat(detector.detect(html, "note.txt")).isEqualTo("text/html");
        assertThat(detector.isAllowedMimeType("text/html")).isFalse();
    }
}
