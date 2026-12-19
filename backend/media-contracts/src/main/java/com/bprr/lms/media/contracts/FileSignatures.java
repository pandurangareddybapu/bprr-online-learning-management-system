package com.bprr.lms.media.contracts;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/** Magic-number based content sniffing. Never trust the client-declared MIME type or extension alone. */
public final class FileSignatures {
    private FileSignatures() {}

    public static Optional<String> detect(byte[] head) {
        if (head == null || head.length < 4) return Optional.empty();
        if (head.length >= 12 && ascii(head, 4, 4).equals("ftyp")) {
            String brand = ascii(head, 8, 4);
            return Optional.of(brand.startsWith("qt") ? "video/quicktime" : "video/mp4");
        }
        if (startsWith(head, 0x1A, 0x45, 0xDF, 0xA3)) return Optional.of("video/webm"); // EBML (webm/mkv)
        if (head.length >= 12 && ascii(head, 0, 4).equals("RIFF") && ascii(head, 8, 4).equals("AVI ")) return Optional.of("video/x-msvideo");
        if (startsWith(head, 0x89, 'P', 'N', 'G')) return Optional.of("image/png");
        if (startsWith(head, 0xFF, 0xD8, 0xFF)) return Optional.of("image/jpeg");
        if (head.length >= 12 && ascii(head, 0, 4).equals("RIFF") && ascii(head, 8, 4).equals("WEBP")) return Optional.of("image/webp");
        if (startsWith(head, '%', 'P', 'D', 'F')) return Optional.of("application/pdf");
        if (startsWith(head, 'P', 'K', 0x03, 0x04)) return Optional.of("application/zip");
        String text = new String(head, 0, Math.min(head.length, 16), StandardCharsets.UTF_8);
        if (text.startsWith("WEBVTT") || text.startsWith("\uFEFFWEBVTT")) return Optional.of("text/vtt");
        return Optional.empty();
    }

    /** Whether the detected type is acceptable for the declared type family. */
    public static boolean compatible(String declared, String detected) {
        if (declared == null || detected == null) return false;
        if (declared.equals(detected)) return true;
        String dFamily = declared.split("/")[0];
        String tFamily = detected.split("/")[0];
        if (dFamily.equals("video") && tFamily.equals("video")) return true;
        if (dFamily.equals("image") && tFamily.equals("image")) return true;
        // Office Open XML documents are zip containers.
        return detected.equals("application/zip") && declared.startsWith("application/vnd.openxmlformats");
    }

    private static boolean startsWith(byte[] data, int... sig) {
        if (data.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) if ((data[i] & 0xFF) != (sig[i] & 0xFF)) return false;
        return true;
    }

    private static String ascii(byte[] data, int offset, int len) {
        return new String(Arrays.copyOfRange(data, offset, offset + len), StandardCharsets.US_ASCII);
    }
}
