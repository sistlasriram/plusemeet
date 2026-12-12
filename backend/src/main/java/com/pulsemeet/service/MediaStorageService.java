package com.pulsemeet.service;

import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.dto.media.PresignUploadRequest;
import com.pulsemeet.dto.media.PresignUploadResponse;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.exception.UnauthorizedException;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.security.MagicByteMimeDetector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.bson.Document;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class MediaStorageService {

    private final String provider;
    private final Path storageRoot;
    private final long maxFileSizeBytes;
    private final long presignTtlSeconds;
    private final String cloudinaryCloudName;
    private final String cloudinaryApiKey;
    private final String cloudinaryApiSecret;
    private final byte[] hmacKey;
    private final MagicByteMimeDetector mimeDetector;
    private final VirusScanService virusScanService;
    private final InputSanitizer inputSanitizer;
    private final GridFsTemplate gridFsTemplate;

    public MediaStorageService(
            @Value("${app.storage.provider:local}") String provider,
            @Value("${app.storage.local-dir:./uploads}") String localDir,
            @Value("${app.storage.max-file-size-bytes:26214400}") long maxFileSizeBytes,
            @Value("${app.storage.presign-ttl-seconds:300}") long presignTtlSeconds,
            @Value("${app.storage.cloudinary-cloud-name:}") String cloudinaryCloudName,
            @Value("${app.storage.cloudinary-api-key:}") String cloudinaryApiKey,
            @Value("${app.storage.cloudinary-api-secret:}") String cloudinaryApiSecret,
            @Value("${app.jwt.secret}") String secret,
            MagicByteMimeDetector mimeDetector,
            VirusScanService virusScanService,
            InputSanitizer inputSanitizer,
            GridFsTemplate gridFsTemplate
    ) {
        this.provider = provider;
        this.storageRoot = Path.of(localDir).toAbsolutePath().normalize();
        this.maxFileSizeBytes = maxFileSizeBytes;
        this.presignTtlSeconds = presignTtlSeconds;
        this.cloudinaryCloudName = cloudinaryCloudName;
        this.cloudinaryApiKey = cloudinaryApiKey;
        this.cloudinaryApiSecret = cloudinaryApiSecret;
        this.hmacKey = secret.getBytes(StandardCharsets.UTF_8);
        this.mimeDetector = mimeDetector;
        this.virusScanService = virusScanService;
        this.inputSanitizer = inputSanitizer;
        this.gridFsTemplate = gridFsTemplate;
    }

    public PresignUploadResponse createPresignedUpload(String userId, PresignUploadRequest request) {
        if (request.sizeBytes() > maxFileSizeBytes) {
            throw new BadRequestException("FILE_TOO_LARGE", "File exceeds maximum allowed size");
        }
        String safeName = sanitizeFileName(request.fileName());
        String fileId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plusSeconds(presignTtlSeconds);
        long expEpoch = expiresAt.getEpochSecond();

        if ("cloudinary".equalsIgnoreCase(provider)
                && cloudinaryCloudName != null && !cloudinaryCloudName.isBlank()
                && cloudinaryApiKey != null && !cloudinaryApiKey.isBlank()
                && cloudinaryApiSecret != null && !cloudinaryApiSecret.isBlank()) {
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String publicId = "pulsemeet/" + userId + "/" + fileId;
            String toSign = "public_id=" + publicId + "&timestamp=" + timestamp + cloudinaryApiSecret;
            String signature = sha1Hex(toSign);
            String uploadUrl = "https://api.cloudinary.com/v1_1/" + cloudinaryCloudName + "/auto/upload";
            Map<String, String> fields = Map.of(
                    "api_key", cloudinaryApiKey,
                    "timestamp", timestamp,
                    "public_id", publicId,
                    "signature", signature
            );
            return new PresignUploadResponse(fileId, "cloudinary", uploadUrl, "POST", "", fields, expiresAt);
        }

        String uploadSig = sign("UPLOAD:" + fileId + ":" + userId + ":" + expEpoch);
        String uploadUrl = "/api/media/upload/" + fileId
                + "?uid=" + urlEncode(userId)
                + "&exp=" + expEpoch
                + "&sig=" + urlEncode(uploadSig)
                + "&name=" + urlEncode(safeName);

        String readUrl = buildSignedFileUrl(fileId, safeName);
        String presignProvider = "mongodb".equalsIgnoreCase(provider) ? "mongodb" : "local";
        return new PresignUploadResponse(fileId, presignProvider, uploadUrl, "PUT", readUrl, Map.of(), expiresAt);
    }

    public AttachmentDto storePresignedUpload(
            String fileId,
            String userId,
            long expEpoch,
            String sig,
            String fileName,
            byte[] content,
            Integer durationSeconds
    ) {
        validateFileId(fileId);
        if (Instant.now().getEpochSecond() > expEpoch) {
            throw new UnauthorizedException("UPLOAD_URL_EXPIRED", "Presigned upload URL has expired");
        }
        String expectedSig = sign("UPLOAD:" + fileId + ":" + userId + ":" + expEpoch);
        if (!constantTimeEquals(expectedSig, sig)) {
            throw new ForbiddenException("INVALID_UPLOAD_SIGNATURE", "Invalid presigned upload signature");
        }
        if (content == null || content.length == 0) {
            throw new BadRequestException("EMPTY_FILE", "Uploaded file is empty");
        }
        if (content.length > maxFileSizeBytes) {
            throw new BadRequestException("FILE_TOO_LARGE", "File exceeds maximum allowed size");
        }

        String safeName = sanitizeFileName(fileName);
        String detectedMime = mimeDetector.detect(content, safeName);
        if (!mimeDetector.isAllowedMimeType(detectedMime)) {
            throw new BadRequestException("UNSUPPORTED_FILE_TYPE",
                    "Detected file type (" + detectedMime + ") is not allowed");
        }

        VirusScanService.VirusScanResult scanResult = virusScanService.scan(content, safeName, detectedMime);
        if (!scanResult.clean()) {
            throw new BadRequestException("VIRUS_DETECTED",
                    "File rejected by security scanner: " + scanResult.threatName());
        }

        if ("mongodb".equalsIgnoreCase(provider)) {
            gridFsTemplate.store(
                    new ByteArrayInputStream(content),
                    fileId,
                    detectedMime,
                    new Document(Map.of(
                            "safeName", safeName,
                            "userId", userId,
                            "durationSeconds", durationSeconds == null ? 0 : durationSeconds
                    ))
            );
        } else {
            try {
                Files.createDirectories(storageRoot);
                Path target = storageRoot.resolve(fileId).normalize();
                if (!target.startsWith(storageRoot)) {
                    throw new BadRequestException("INVALID_PATH", "Invalid storage path");
                }
                Files.write(target, content);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to store uploaded file", e);
            }
        }

        String readUrl = buildSignedFileUrl(fileId, safeName);
        return new AttachmentDto(readUrl, safeName, detectedMime, content.length, durationSeconds);
    }

    public LoadedFile loadSignedFile(String fileId, long expEpoch, String sig, String fileName) {
        validateFileId(fileId);
        if (Instant.now().getEpochSecond() > expEpoch) {
            throw new UnauthorizedException("FILE_URL_EXPIRED", "Signed file URL has expired");
        }
        String expectedSig = sign("READ:" + fileId + ":" + expEpoch);
        if (!constantTimeEquals(expectedSig, sig)) {
            throw new ForbiddenException("INVALID_FILE_SIGNATURE", "Invalid file signature");
        }

        String safeName = sanitizeFileName(fileName);
        if ("mongodb".equalsIgnoreCase(provider)) {
            try {
                var storedFile = gridFsTemplate.findOne(Query.query(Criteria.where("filename").is(fileId)));
                if (storedFile == null) {
                    throw new ResourceNotFoundException("FILE_NOT_FOUND", "File not found");
                }
                try (var input = gridFsTemplate.getResource(storedFile).getInputStream()) {
                    byte[] header = input.readAllBytes();
                    String mime = mimeDetector.detect(header, safeName);
                    boolean inlineSafe = mime.startsWith("image/")
                            || mime.startsWith("video/")
                            || mime.startsWith("audio/")
                            || "application/pdf".equals(mime);
                    return new LoadedFile(new ByteArrayResource(header), safeName, mime, inlineSafe);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read stored file", e);
            }
        }

        Path path = storageRoot.resolve(fileId).normalize();
        if (!path.startsWith(storageRoot) || !Files.exists(path)) {
            throw new ResourceNotFoundException("FILE_NOT_FOUND", "File not found");
        }

        try {
            byte[] header = Files.readAllBytes(path);
            String mime = mimeDetector.detect(header, safeName);
            boolean inlineSafe = mime.startsWith("image/")
                    || mime.startsWith("video/")
                    || mime.startsWith("audio/")
                    || "application/pdf".equals(mime);
            return new LoadedFile(new FileSystemResource(path), safeName, mime, inlineSafe);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read stored file", e);
        }
    }

    private String buildSignedFileUrl(String fileId, String safeName) {
        // 7-day signed read link for chat attachments
        long readExp = Instant.now().plusSeconds(604800).getEpochSecond();
        String readSig = sign("READ:" + fileId + ":" + readExp);
        return "/api/media/files/" + fileId
                + "?exp=" + readExp
                + "&sig=" + urlEncode(readSig)
                + "&name=" + urlEncode(safeName);
    }

    private void validateFileId(String fileId) {
        if (fileId == null || !fileId.matches("^[a-fA-F0-9\\-]{8,64}$")) {
            throw new BadRequestException("INVALID_FILE_ID", "Invalid file identifier");
        }
    }

    private String sanitizeFileName(String raw) {
        String cleaned = inputSanitizer.sanitizePlainText(raw);
        if (cleaned == null || cleaned.isBlank()) {
            return "file.bin";
        }
        String base = cleaned.replaceAll("[\\\\/:*?\"<>|]", "_");
        return base.length() > 120 ? base.substring(0, 120) : base;
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            byte[] sig = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC signing failure", e);
        }
    }

    private String sha1Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-1 failure", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    public record LoadedFile(Resource resource, String fileName, String mimeType, boolean inlineSafe) {}
}
