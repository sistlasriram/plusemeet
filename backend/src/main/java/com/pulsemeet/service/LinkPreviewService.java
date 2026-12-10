package com.pulsemeet.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.model.Message;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.security.TokenHashUtil;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class LinkPreviewService {

    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s<>\"]+)");
    private static final int MAX_BODY_BYTES = 262_144;
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final InputSanitizer inputSanitizer;
    private final HttpClient httpClient;

    @Autowired
    public LinkPreviewService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            InputSanitizer inputSanitizer
    ) {
        this(
                redisTemplate,
                objectMapper,
                inputSanitizer,
                HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .connectTimeout(Duration.ofSeconds(3))
                        .build()
        );
    }

    LinkPreviewService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            InputSanitizer inputSanitizer,
            HttpClient httpClient
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.inputSanitizer = inputSanitizer;
        this.httpClient = httpClient;
    }

    public Message.LinkPreview extractAndFetchPreview(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher matcher = URL_PATTERN.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String rawUrl = matcher.group(1);
        return fetchPreview(rawUrl);
    }

    public Message.LinkPreview fetchPreview(String rawUrl) {
        URI uri = validatePublicHttpUri(rawUrl);
        if (uri == null) {
            return null;
        }

        String cacheKey = "linkpreview:" + TokenHashUtil.sha256Hex(uri.toString());
        try {
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return "NONE".equals(cached)
                        ? null
                        : objectMapper.readValue(cached, Message.LinkPreview.class);
            }
        } catch (Exception ignored) {
            // Fall through to live fetch
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(3))
                    .header("User-Agent", "PulseMeetLinkPreview/1.0")
                    .header("Accept", "text/html,application/xhtml+xml")
                    .GET()
                    .build();

            HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                cacheNegative(cacheKey);
                return null;
            }

            String contentType = response.headers().firstValue("Content-Type").orElse("");
            if (!contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
                cacheNegative(cacheKey);
                return null;
            }

            byte[] bytes;
            try (InputStream is = response.body()) {
                bytes = is.readNBytes(MAX_BODY_BYTES);
            }
            String html = new String(bytes, StandardCharsets.UTF_8);
            Document doc = Jsoup.parse(html, uri.toString());

            String title = firstNonBlank(
                    metaAttr(doc, "meta[property=og:title]", "content"),
                    doc.title()
            );
            String description = firstNonBlank(
                    metaAttr(doc, "meta[property=og:description]", "content"),
                    metaAttr(doc, "meta[name=description]", "content")
            );
            String imageUrl = inputSanitizer.sanitizeUrl(
                    metaAttr(doc, "meta[property=og:image]", "content")
            );

            if (title == null && description == null) {
                cacheNegative(cacheKey);
                return null;
            }

            Message.LinkPreview preview = new Message.LinkPreview();
            preview.setUrl(uri.toString());
            preview.setTitle(inputSanitizer.sanitizePlainText(truncate(title, 160)));
            preview.setDescription(inputSanitizer.sanitizePlainText(truncate(description, 280)));
            preview.setImageUrl(imageUrl);

            try {
                redisTemplate.opsForValue().set(
                        cacheKey, objectMapper.writeValueAsString(preview), CACHE_TTL);
            } catch (Exception ignored) {
                // Ignore cache write errors
            }
            return preview;
        } catch (Exception ex) {
            cacheNegative(cacheKey);
            return null;
        }
    }

    /**
     * Enforces strict SSRF protection: only public http/https URLs with non-private resolved IPs.
     */
    public URI validatePublicHttpUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                return null;
            }
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return null;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            if ("localhost".equals(lowerHost)
                    || lowerHost.endsWith(".local")
                    || lowerHost.endsWith(".internal")) {
                return null;
            }

            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return null;
            }
            for (InetAddress addr : addresses) {
                if (isPrivateOrReservedAddress(addr)) {
                    return null;
                }
            }
            return uri;
        } catch (Exception ex) {
            return null;
        }
    }

    boolean isPrivateOrReservedAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress()
                || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] raw = addr.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            // 100.64.0.0/10 CGNAT, 0.0.0.0/8, 169.254.0.0/16 metadata
            if (b0 == 0 || b0 == 127 || b0 == 10) return true;
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;
            if (b0 == 169 && b1 == 254) return true;
            if (b0 == 172 && b1 >= 16 && b1 <= 31) return true;
            if (b0 == 192 && b1 == 168) return true;
        } else if (raw.length == 16) {
            int b0 = raw[0] & 0xFF;
            // IPv6 Unique Local Address fc00::/7
            if ((b0 & 0xFE) == 0xFC) return true;
        }
        return false;
    }

    private void cacheNegative(String cacheKey) {
        try {
            redisTemplate.opsForValue().set(cacheKey, "NONE", Duration.ofMinutes(10));
        } catch (Exception ignored) {
            // Ignore cache errors
        }
    }

    private String metaAttr(Document doc, String cssQuery, String attr) {
        var el = doc.selectFirst(cssQuery);
        return el != null ? el.attr(attr) : null;
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return null;
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() > max ? val.substring(0, max) : val;
    }
}
