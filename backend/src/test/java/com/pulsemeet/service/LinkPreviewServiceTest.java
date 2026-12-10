package com.pulsemeet.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.model.Message;
import com.pulsemeet.security.InputSanitizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.net.InetAddress;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LinkPreviewServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private HttpClient httpClient;
    @Mock private HttpResponse<InputStream> httpResponse;

    private LinkPreviewService linkPreviewService;

    @BeforeEach
    void setUp() {
        linkPreviewService = new LinkPreviewService(
                redisTemplate, new ObjectMapper(), new InputSanitizer(), httpClient);
    }

    @Test
    void validatePublicHttpUri_blocksPrivateLoopbackMetadataAndNonHttpSchemes() throws Exception {
        assertThat(linkPreviewService.validatePublicHttpUri("file:///etc/passwd")).isNull();
        assertThat(linkPreviewService.validatePublicHttpUri("http://localhost:8080/admin")).isNull();
        assertThat(linkPreviewService.validatePublicHttpUri("http://127.0.0.1/secret")).isNull();
        assertThat(linkPreviewService.validatePublicHttpUri("http://169.254.169.254/latest/meta-data/")).isNull();
        assertThat(linkPreviewService.validatePublicHttpUri("http://10.0.0.5/internal")).isNull();
        assertThat(linkPreviewService.validatePublicHttpUri("http://192.168.1.10/")).isNull();
        assertThat(linkPreviewService.isPrivateOrReservedAddress(InetAddress.getByName("172.16.0.1"))).isTrue();
        assertThat(linkPreviewService.isPrivateOrReservedAddress(InetAddress.getByName("100.64.0.1"))).isTrue();
        assertThat(linkPreviewService.isPrivateOrReservedAddress(InetAddress.getByName("93.184.216.34"))).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void fetchPreview_parsesOpenGraphHtmlAndCaches() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenReturn(null);

        String html = """
                <html><head>
                  <meta property="og:title" content="Example Domain"/>
                  <meta property="og:description" content="Sample description"/>
                  <meta property="og:image" content="https://example.com/og.png"/>
                </head><body></body></html>
                """;
        when(httpResponse.statusCode()).thenReturn(200);
        when(httpResponse.headers()).thenReturn(
                HttpHeaders.of(Map.of("Content-Type", List.of("text/html; charset=utf-8")), (a, b) -> true));
        when(httpResponse.body()).thenReturn(new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(httpResponse);

        Message.LinkPreview preview = linkPreviewService.extractAndFetchPreview("Check https://93.184.216.34/page");

        assertThat(preview).isNotNull();
        assertThat(preview.getTitle()).isEqualTo("Example Domain");
        assertThat(preview.getDescription()).isEqualTo("Sample description");
        assertThat(preview.getImageUrl()).isEqualTo("https://example.com/og.png");
        verify(valueOps).set(anyString(), anyString(), any());
    }
}
