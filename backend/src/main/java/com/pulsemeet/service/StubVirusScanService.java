package com.pulsemeet.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Stub virus scanner implementation (drop-in point for ClamAV / ICAP in production).
 * Detects the standard EICAR antivirus test signature and rejects Windows/ELF executables.
 */
@Service
public class StubVirusScanService implements VirusScanService {

    private static final String EICAR_SIGNATURE =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    @Override
    public VirusScanResult scan(byte[] content, String fileName, String detectedMimeType) {
        if (content == null || content.length == 0) {
            return VirusScanResult.ok();
        }
        String prefix = new String(content, 0, Math.min(content.length, 512), StandardCharsets.ISO_8859_1);
        if (prefix.contains(EICAR_SIGNATURE)) {
            return VirusScanResult.infected("EICAR-Test-Signature");
        }
        if ("application/x-msdownload".equals(detectedMimeType)
                || "application/x-elf".equals(detectedMimeType)) {
            return VirusScanResult.infected("Blocked-Executable-Binary");
        }
        return VirusScanResult.ok();
    }
}
