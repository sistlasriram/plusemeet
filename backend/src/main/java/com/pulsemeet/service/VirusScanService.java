package com.pulsemeet.service;

public interface VirusScanService {

    VirusScanResult scan(byte[] content, String fileName, String detectedMimeType);

    record VirusScanResult(boolean clean, String threatName) {
        public static VirusScanResult ok() {
            return new VirusScanResult(true, null);
        }

        public static VirusScanResult infected(String threatName) {
            return new VirusScanResult(false, threatName);
        }
    }
}
