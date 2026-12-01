package com.hotelhub.service;

import com.hotelhub.exception.ValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorage {

    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final Path directory;

    public FileStorage(@Value("${hotelhub.upload-dir}") String uploadDir) throws IOException {
        this.directory = Path.of(uploadDir).toAbsolutePath();
        Files.createDirectories(directory);
    }

    public String store(MultipartFile file, String prefix) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Choose an image.", Map.of("image", "Choose an image."));
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ValidationException("Use a JPG, PNG, WEBP, or GIF image of 5 MB or less.",
                    Map.of("image", "Use a JPG, PNG, WEBP, or GIF image of 5 MB or less."));
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("The image could not be saved.", Map.of("image", "The image could not be saved."));
        }
        String type = sniff(bytes);
        if (type == null || !TYPES.contains(type)) {
            throw new ValidationException("Use a JPG, PNG, WEBP, or GIF image of 5 MB or less.",
                    Map.of("image", "Use a JPG, PNG, WEBP, or GIF image of 5 MB or less."));
        }
        String extension = switch (type) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> ".jpg";
        };
        String name = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + extension;
        try {
            Files.write(directory.resolve(name), bytes);
        } catch (IOException ex) {
            throw new ValidationException("The image could not be saved.", Map.of("image", "The image could not be saved."));
        }
        return "/uploads/" + name;
    }

    private static String sniff(byte[] bytes) {
        if (bytes.length >= 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        if (bytes.length >= 8
                && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return "image/png";
        }
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8'
                && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a') {
            return "image/gif";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }
}
