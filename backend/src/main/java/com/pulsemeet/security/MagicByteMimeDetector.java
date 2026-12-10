package com.pulsemeet.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Detects file MIME types strictly from magic bytes / header inspection rather than trusting client headers.
 */
@Component
public class MagicByteMimeDetector {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/gif",
            "image/webp",
            "video/mp4",
            "video/webm",
            "audio/webm",
            "audio/ogg",
            "audio/mpeg",
            "audio/wav",
            "application/pdf",
            "application/zip",
            "text/plain"
    );

    public String detect(byte[] bytes, String fileName) {
        if (bytes == null || bytes.length < 4) {
            return "application/octet-stream";
        }

        // Executables -> explicitly classify so scanner/validator rejects them
        if (bytes[0] == 'M' && bytes[1] == 'Z') {
            return "application/x-msdownload";
        }
        if (bytes[0] == 0x7F && bytes[1] == 'E' && bytes[2] == 'L' && bytes[3] == 'F') {
            return "application/x-elf";
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return "image/png";
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // GIF87a / GIF89a
        if (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8') {
            return "image/gif";
        }
        // RIFF....WEBP or WAVE
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F') {
            if (bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
                return "image/webp";
            }
            if (bytes[8] == 'W' && bytes[9] == 'A' && bytes[10] == 'V' && bytes[11] == 'E') {
                return "audio/wav";
            }
        }
        // PDF: %PDF-
        if (bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') {
            return "application/pdf";
        }
        // MP4: ....ftyp
        if (bytes.length >= 12 && bytes[4] == 'f' && bytes[5] == 't' && bytes[6] == 'y' && bytes[7] == 'p') {
            return "video/mp4";
        }
        // EBML / WebM: 1A 45 DF A3
        if ((bytes[0] & 0xFF) == 0x1A && (bytes[1] & 0xFF) == 0x45
                && (bytes[2] & 0xFF) == 0xDF && (bytes[3] & 0xFF) == 0xA3) {
            String lower = fileName != null ? fileName.toLowerCase(Locale.ROOT) : "";
            return lower.contains("voice") || lower.endsWith(".weba") || lower.endsWith(".ogg")
                    ? "audio/webm"
                    : "video/webm";
        }
        // OGG: OggS
        if (bytes[0] == 'O' && bytes[1] == 'g' && bytes[2] == 'g' && bytes[3] == 'S') {
            return "audio/ogg";
        }
        // MP3: ID3 or FF FB
        if ((bytes[0] == 'I' && bytes[1] == 'D' && bytes[2] == '3')
                || ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xE0) == 0xE0)) {
            return "audio/mpeg";
        }
        // ZIP / Office Open XML: PK 03 04
        if (bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 0x03 && bytes[3] == 0x04) {
            return "application/zip";
        }

        // Plain text check (reject HTML/SVG script markup!)
        if (isLikelyPlainText(bytes)) {
            String sample = new String(bytes, 0, Math.min(bytes.length, 512), StandardCharsets.UTF_8)
                    .toLowerCase(Locale.ROOT);
            if (sample.contains("<html") || sample.contains("<script") || sample.contains("<svg")) {
                return "text/html";
            }
            return "text/plain";
        }

        return "application/octet-stream";
    }

    public boolean isAllowedMimeType(String mimeType) {
        return mimeType != null && ALLOWED_MIME_TYPES.contains(mimeType);
    }

    private boolean isLikelyPlainText(byte[] bytes) {
        int len = Math.min(bytes.length, 512);
        for (int i = 0; i < len; i++) {
            int b = bytes[i] & 0xFF;
            if (b == 0) return false;
            if (b < 0x09 || (b > 0x0D && b < 0x20)) {
                return false;
            }
        }
        return true;
    }
}
