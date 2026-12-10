package com.pulsemeet.security;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class InputSanitizer {

    private static final Document.OutputSettings NO_PRETTY_PRINT =
            new Document.OutputSettings().prettyPrint(false);

    /**
     * Strips all HTML tags and unsafe markup to prevent XSS while preserving line breaks.
     */
    public String sanitizePlainText(String input) {
        if (input == null) {
            return null;
        }
        String normalized = input.replace("\r\n", "\n").replace("\r", "\n");
        String cleaned = Jsoup.clean(normalized, "", Safelist.none(), NO_PRETTY_PRINT);
        return cleaned.trim();
    }

    /**
     * Validates and sanitizes an optional URL (avatar/link), allowing only http/https schemes.
     */
    public String sanitizeUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return null;
        }
        if (lower.contains("javascript:") || lower.contains("data:") || lower.contains("vbscript:")) {
            return null;
        }
        return Jsoup.clean(trimmed, "", Safelist.none(), NO_PRETTY_PRINT);
    }
}
